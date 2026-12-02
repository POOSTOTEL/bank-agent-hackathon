package by.bankagent.retrieval.counterparty.infra;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import by.bankagent.retrieval.counterparty.CounterpartyEntry;
import by.bankagent.retrieval.counterparty.Embedding;
import by.bankagent.retrieval.counterparty.EntryHit;
import by.bankagent.retrieval.counterparty.IndexState;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * The counterparty index in PostgreSQL. Every query is bound to one client and limited. Sets of rows
 * are passed to a statement as one JSON parameter, so a refresh takes a fixed number of statements
 * whatever the size of the directory.
 */
@Repository
public class CounterpartyIndexRepository {

    /** Directory entries first, then recipients known from payments, the latest payment first. */
    private static final String SELECT_ENTRIES = """
            SELECT counterparty_id, source_document_id, name, unp, account, bank_name, bank_bic
            FROM counterparty_entry
            WHERE client_id = :clientId AND %s
            ORDER BY counterparty_id NULLS LAST, source_document_id DESC, account
            """;

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public CounterpartyIndexRepository(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public Optional<IndexState> findState(long clientId) {
        return jdbc.sql("""
                        SELECT refreshed_at, entries, embedded
                        FROM counterparty_index_state
                        WHERE client_id = :clientId
                        """)
                .param("clientId", clientId)
                .query((row, rowNumber) -> new IndexState(
                        row.getTimestamp("refreshed_at").toInstant(), row.getInt("entries"), row.getBoolean("embedded")))
                .optional();
    }

    public void saveState(long clientId, IndexState state) {
        jdbc.sql("""
                        INSERT INTO counterparty_index_state (client_id, refreshed_at, entries, embedded)
                        VALUES (:clientId, :refreshedAt, :entries, :embedded)
                        ON CONFLICT (client_id) DO UPDATE
                        SET refreshed_at = EXCLUDED.refreshed_at, entries = EXCLUDED.entries, embedded = EXCLUDED.embedded
                        """)
                .param("clientId", clientId)
                .param("refreshedAt", Timestamp.from(state.refreshedAt()))
                .param("entries", state.entries())
                .param("embedded", state.embedded())
                .update();
    }

    /**
     * Makes the index of the client equal to the given entries. An entry whose name did not change
     * keeps its embedding; a new or renamed one is left without it.
     */
    @Transactional
    public void replaceEntries(long clientId, List<CounterpartyEntry> entries) {
        String rows = json.writeValueAsString(entries.stream().map(CounterpartyIndexRepository::row).toList());
        jdbc.sql("""
                        DELETE FROM counterparty_entry entry
                        WHERE entry.client_id = :clientId
                          AND NOT EXISTS (
                              SELECT 1
                              FROM jsonb_to_recordset(CAST(:rows AS jsonb)) AS fresh (unp text, account text)
                              WHERE fresh.unp = entry.unp AND fresh.account = entry.account)
                        """)
                .param("clientId", clientId)
                .param("rows", rows)
                .update();
        jdbc.sql("""
                        INSERT INTO counterparty_entry (client_id, counterparty_id, source_document_id, name,
                                                        normalized_name, unp, account, bank_name, bank_bic)
                        SELECT :clientId, fresh.counterparty_id, fresh.source_document_id, fresh.name,
                               fresh.normalized_name, fresh.unp, fresh.account, fresh.bank_name, fresh.bank_bic
                        FROM jsonb_to_recordset(CAST(:rows AS jsonb)) AS fresh (
                            counterparty_id text, source_document_id bigint, name text, normalized_name text,
                            unp text, account text, bank_name text, bank_bic text)
                        ON CONFLICT (client_id, unp, account) DO UPDATE
                        SET counterparty_id = EXCLUDED.counterparty_id,
                            source_document_id = EXCLUDED.source_document_id,
                            name = EXCLUDED.name,
                            normalized_name = EXCLUDED.normalized_name,
                            bank_name = EXCLUDED.bank_name,
                            bank_bic = EXCLUDED.bank_bic,
                            embedding = CASE WHEN counterparty_entry.normalized_name = EXCLUDED.normalized_name
                                             THEN counterparty_entry.embedding END
                        """)
                .param("clientId", clientId)
                .param("rows", rows)
                .update();
    }

    public List<String> findNamesWithoutEmbedding(long clientId, int limit) {
        return jdbc.sql("""
                        SELECT DISTINCT normalized_name
                        FROM counterparty_entry
                        WHERE client_id = :clientId AND embedding IS NULL
                        ORDER BY normalized_name
                        LIMIT :limit
                        """)
                .param("clientId", clientId)
                .param("limit", limit)
                .query(String.class)
                .list();
    }

    /**
     * @param embeddings embeddings of the names, in the same order
     */
    public void saveEmbeddings(long clientId, List<String> normalizedNames, List<Embedding> embeddings) {
        List<Map<String, String>> rows = new ArrayList<>();
        for (int index = 0; index < normalizedNames.size(); index++) {
            rows.add(Map.of(
                    "normalized_name", normalizedNames.get(index),
                    "embedding", embeddings.get(index).toVectorLiteral()));
        }
        jdbc.sql("""
                        UPDATE counterparty_entry entry
                        SET embedding = CAST(embedded.embedding AS vector)
                        FROM jsonb_to_recordset(CAST(:rows AS jsonb)) AS embedded (normalized_name text, embedding text)
                        WHERE entry.client_id = :clientId AND entry.normalized_name = embedded.normalized_name
                        """)
                .param("clientId", clientId)
                .param("rows", json.writeValueAsString(rows))
                .update();
    }

    public List<CounterpartyEntry> findByUnp(long clientId, String unp) {
        return jdbc.sql(SELECT_ENTRIES.formatted("unp = :unp"))
                .param("clientId", clientId)
                .param("unp", unp)
                .query(CounterpartyIndexRepository::entry)
                .list();
    }

    /**
     * @param unps a handful of UNPs: the counterparties of one answer
     */
    public List<CounterpartyEntry> findByUnps(long clientId, Collection<String> unps) {
        return jdbc.sql(SELECT_ENTRIES.formatted("unp IN (:unps)"))
                .param("clientId", clientId)
                .param("unps", unps)
                .query(CounterpartyIndexRepository::entry)
                .list();
    }

    /**
     * Entries of the first counterparties of the client by name; one counterparty is one UNP with all its entries.
     */
    public List<CounterpartyEntry> listByName(long clientId, int counterparties) {
        return jdbc.sql("""
                        SELECT entry.counterparty_id, entry.source_document_id, entry.name, entry.unp, entry.account,
                               entry.bank_name, entry.bank_bic
                        FROM counterparty_entry entry
                        JOIN (
                            SELECT unp, min(name) AS first_name
                            FROM counterparty_entry
                            WHERE client_id = :clientId
                            GROUP BY unp
                            ORDER BY first_name, unp
                            LIMIT :limit
                        ) listed ON listed.unp = entry.unp
                        WHERE entry.client_id = :clientId
                        ORDER BY listed.first_name, listed.unp, entry.counterparty_id NULLS LAST,
                                 entry.source_document_id DESC, entry.account
                        """)
                .param("clientId", clientId)
                .param("limit", counterparties)
                .query(CounterpartyIndexRepository::entry)
                .list();
    }

    public List<CounterpartyEntry> findByAccount(long clientId, String account) {
        return jdbc.sql(SELECT_ENTRIES.formatted("account = :account"))
                .param("clientId", clientId)
                .param("account", account)
                .query(CounterpartyIndexRepository::entry)
                .list();
    }

    /**
     * Entries whose name is similar to the query by trigrams, as a whole or in one of its words, best first;
     * of names that contain the query equally well the one closer to it as a whole goes first.
     * The transaction exists only to scope the similarity thresholds of the GIN-indexed operators to this query.
     */
    @Transactional(readOnly = true)
    public List<EntryHit> searchByName(long clientId, String normalizedQuery, double threshold, int limit) {
        jdbc.sql("""
                        SELECT set_config('pg_trgm.similarity_threshold', :threshold, true),
                               set_config('pg_trgm.word_similarity_threshold', :threshold, true)
                        """)
                .param("threshold", String.valueOf(threshold))
                .query((row, rowNumber) -> row.getString(1))
                .single();
        return jdbc.sql("""
                        SELECT counterparty_id, source_document_id, name, unp, account, bank_name, bank_bic,
                               GREATEST(similarity(normalized_name, :query),
                                        word_similarity(:query, normalized_name)) AS similarity
                        FROM counterparty_entry
                        WHERE client_id = :clientId
                          AND (normalized_name % :query OR :query <% normalized_name)
                        ORDER BY similarity DESC, similarity(normalized_name, :query) DESC, id
                        LIMIT :limit
                        """)
                .param("clientId", clientId)
                .param("query", normalizedQuery)
                .param("limit", limit)
                .query(CounterpartyIndexRepository::hit)
                .list();
    }

    /**
     * Entries nearest to the query embedding by cosine distance, nearest first. The transaction scopes
     * the iterative scan setting: with it the HNSW index keeps scanning until enough rows of this client are found.
     */
    @Transactional(readOnly = true)
    public List<EntryHit> searchByEmbedding(long clientId, Embedding query, int limit) {
        jdbc.sql("SELECT set_config('hnsw.iterative_scan', 'relaxed_order', true)")
                .query((row, rowNumber) -> row.getString(1))
                .single();
        return jdbc.sql("""
                        SELECT counterparty_id, source_document_id, name, unp, account, bank_name, bank_bic,
                               1 - (embedding <=> CAST(:query AS vector)) AS similarity
                        FROM counterparty_entry
                        WHERE client_id = :clientId AND embedding IS NOT NULL
                        ORDER BY embedding <=> CAST(:query AS vector)
                        LIMIT :limit
                        """)
                .param("clientId", clientId)
                .param("query", query.toVectorLiteral())
                .param("limit", limit)
                .query(CounterpartyIndexRepository::hit)
                .list();
    }

    private static Map<String, Object> row(CounterpartyEntry entry) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("counterparty_id", entry.counterpartyId());
        row.put("source_document_id", entry.sourceDocumentId());
        row.put("name", entry.name());
        row.put("normalized_name", entry.normalizedName());
        row.put("unp", entry.unp());
        row.put("account", entry.account());
        row.put("bank_name", entry.bankName());
        row.put("bank_bic", entry.bankBic());
        return row;
    }

    private static EntryHit hit(ResultSet row, int rowNumber) throws SQLException {
        return new EntryHit(entry(row, rowNumber), row.getDouble("similarity"));
    }

    private static CounterpartyEntry entry(ResultSet row, int rowNumber) throws SQLException {
        return new CounterpartyEntry(
                row.getString("counterparty_id"),
                row.getObject("source_document_id", Long.class),
                row.getString("name"),
                row.getString("unp"),
                row.getString("account"),
                row.getString("bank_name"),
                row.getString("bank_bic"));
    }
}
