package by.bankagent.retrieval.counterparty;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import by.bankagent.retrieval.counterparty.infra.CounterpartyIndexRepository;
import by.bankagent.retrieval.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.TransactionTemplate;

class CounterpartyIndexRepositoryTest extends IntegrationTest {

    private static final long CLIENT = 2000000030L;
    private static final long OTHER_CLIENT = 2000000020L;
    private static final double TRIGRAM_THRESHOLD = 0.25;

    @Autowired
    private CounterpartyIndexRepository repository;

    @Autowired
    private TransactionTemplate transaction;

    @Test
    void findsEntriesByTrigramsOfTheirNamesBestFirst() {
        repository.replaceEntries(CLIENT, List.of(
                entry("CP-1", "ООО Вектор Плюс", "100000001"),
                entry("CP-2", "ООО Вектор", "100000002"),
                entry("CP-3", "ООО Ромашка", "100000003")));

        List<EntryHit> hits = repository.searchByName(CLIENT, "вектор", TRIGRAM_THRESHOLD, 10);

        assertThat(hits).extracting(hit -> hit.entry().name()).containsExactly("ООО Вектор", "ООО Вектор Плюс");
        assertThat(hits.get(0).similarity()).isCloseTo(1.0, within(0.0001));
        assertThat(hits.get(0).entry()).isEqualTo(entry("CP-2", "ООО Вектор", "100000002"));
    }

    @Test
    void findsNameByOneOfItsWordsAndByMisspelledWord() {
        repository.replaceEntries(CLIENT, List.of(
                entry("CP-1", "ООО Бизнес-центр Меридиан", "100000001"),
                entry("CP-2", "ООО Альфа", "100000002")));

        assertThat(repository.searchByName(CLIENT, "меридиан", TRIGRAM_THRESHOLD, 10))
                .extracting(hit -> hit.entry().name()).containsExactly("ООО Бизнес-центр Меридиан");
        assertThat(repository.searchByName(CLIENT, "алфе", TRIGRAM_THRESHOLD, 10))
                .extracting(hit -> hit.entry().name()).containsExactly("ООО Альфа");
    }

    @Test
    void appliesTrigramThreshold() {
        repository.replaceEntries(CLIENT, List.of(entry("CP-2", "ООО Альфа", "100000002")));

        assertThat(repository.searchByName(CLIENT, "алфе", 0.9, 10)).isEmpty();
    }

    @Test
    void limitsTrigramSearchToClientAndToNumberOfRows() {
        repository.replaceEntries(CLIENT, List.of(
                entry("CP-1", "ООО Вектор Один", "100000001"),
                entry("CP-2", "ООО Вектор Два", "100000002"),
                entry("CP-3", "ООО Вектор Три", "100000003")));
        repository.replaceEntries(OTHER_CLIENT, List.of(entry("CP-9", "ООО Вектор", "100000009")));

        assertThat(repository.searchByName(CLIENT, "вектор", TRIGRAM_THRESHOLD, 2)).hasSize(2);
        assertThat(repository.searchByName(CLIENT, "вектор", TRIGRAM_THRESHOLD, 10))
                .extracting(hit -> hit.entry().counterpartyId()).containsExactlyInAnyOrder("CP-1", "CP-2", "CP-3");
    }

    @Test
    void findsNearestEntriesByCosineDistanceOfEmbeddings() {
        repository.replaceEntries(CLIENT, List.of(
                entry("CP-1", "ООО Первый", "100000001"),
                entry("CP-2", "ООО Второй", "100000002"),
                entry("CP-3", "ООО Третий", "100000003"),
                entry("CP-4", "ООО Без вектора", "100000004")));
        repository.replaceEntries(OTHER_CLIENT, List.of(entry("CP-9", "ООО Чужой", "100000009")));
        repository.saveEmbeddings(CLIENT, List.of("первый", "второй", "третий"),
                List.of(embedding(1, 0), embedding(1, 1), embedding(0, 1)));
        repository.saveEmbeddings(OTHER_CLIENT, List.of("чужой"), List.of(embedding(1, 0)));

        List<EntryHit> hits = repository.searchByEmbedding(CLIENT, embedding(1, 0), 10);

        assertThat(hits).extracting(hit -> hit.entry().counterpartyId()).containsExactly("CP-1", "CP-2", "CP-3");
        assertThat(hits.get(0).similarity()).isCloseTo(1.0, within(0.0001));
        assertThat(hits.get(1).similarity()).isCloseTo(0.7071, within(0.0001));
        assertThat(hits.get(2).similarity()).isCloseTo(0.0, within(0.0001));
        assertThat(repository.searchByEmbedding(CLIENT, embedding(1, 0), 2)).hasSize(2);
    }

    @Test
    void usesIndexesForSearchAndLookup() {
        repository.replaceEntries(CLIENT, List.of(entry("CP-1", "ООО Вектор", "100000001")));

        // Within one client the planner picks between the client's rows and the trigram index by their size,
        // so the operators are checked against the trigram index on the whole table, and the client query
        // only for not reading the table through.
        assertThat(planWithoutSequentialScan("""
                EXPLAIN SELECT id FROM counterparty_entry
                WHERE normalized_name % 'вектор' OR 'вектор' <% normalized_name
                """)).contains("counterparty_entry_name_trgm_idx");
        assertThat(planWithoutSequentialScan("""
                EXPLAIN SELECT id FROM counterparty_entry
                WHERE client_id = 2000000030 AND (normalized_name % 'вектор' OR 'вектор' <% normalized_name)
                """)).doesNotContain("Seq Scan");
        assertThat(planWithoutSequentialScan(
                "EXPLAIN SELECT id FROM counterparty_entry ORDER BY embedding <=> CAST('%s' AS vector) LIMIT 5"
                        .formatted(embedding(1, 0).toVectorLiteral())))
                .contains("counterparty_entry_embedding_idx");
        // Both indexes lead with the client; which of them a table of one row is read by is up to the planner.
        assertThat(planWithoutSequentialScan(
                "EXPLAIN SELECT id FROM counterparty_entry WHERE client_id = 2000000030 AND unp = '100000001'"))
                .containsAnyOf("counterparty_entry_account_unique", "counterparty_entry_account_idx");
        assertThat(planWithoutSequentialScan(
                "EXPLAIN SELECT id FROM counterparty_entry WHERE client_id = 2000000030 AND account = 'BY1'"))
                .contains("counterparty_entry_account_idx");
    }

    @Test
    void keepsEmbeddingOfUnchangedNameAndDropsItForRenamedEntry() {
        repository.replaceEntries(CLIENT, List.of(
                entry("CP-1", "ООО Вектор", "100000001"),
                entry("CP-2", "ООО Альфа", "100000002"),
                entry("CP-3", "ООО Гамма", "100000003")));
        repository.saveEmbeddings(CLIENT, List.of("вектор", "альфа", "гамма"),
                List.of(embedding(1, 0), embedding(0, 1), embedding(1, 1)));

        repository.replaceEntries(CLIENT, List.of(
                entry("CP-1", "ООО «Вектор»", "100000001"),
                entry("CP-2", "ООО Альфа Групп", "100000002")));

        assertThat(repository.findNamesWithoutEmbedding(CLIENT, 10)).containsExactly("альфа групп");
        assertThat(repository.findByUnp(CLIENT, "100000001"))
                .containsExactly(entry("CP-1", "ООО «Вектор»", "100000001"));
        assertThat(repository.findByUnp(CLIENT, "100000003")).isEmpty();
    }

    @Test
    void listsNamesWithoutEmbeddingOnceInOrderAndUpToLimit() {
        repository.replaceEntries(CLIENT, List.of(
                entry("CP-1", "ООО Гамма", "100000001"),
                new CounterpartyEntry("CP-2", null, "ООО Гамма", "100000001", "BY-second", null, null),
                entry("CP-3", "ООО Альфа", "100000003"),
                entry("CP-4", "ООО Бета", "100000004")));

        assertThat(repository.findNamesWithoutEmbedding(CLIENT, 10)).containsExactly("альфа", "бета", "гамма");
        assertThat(repository.findNamesWithoutEmbedding(CLIENT, 2)).containsExactly("альфа", "бета");
    }

    @Test
    void returnsEntriesOfCounterpartyWithDirectoryEntriesFirstThenLatestPayment() {
        CounterpartyEntry second = new CounterpartyEntry("CP-16", null, "ООО АСТРА", "100000007", "BY-2", null, null);
        CounterpartyEntry first = new CounterpartyEntry("CP-07", null, "ООО АСТРА", "100000007", "BY-1", "Банк", "BIC");
        CounterpartyEntry paidEarlier = new CounterpartyEntry(null, 500L, "ООО АСТРА", "100000007", "BY-3", null, null);
        CounterpartyEntry paidLater = new CounterpartyEntry(null, 900L, "ООО АСТРА", "100000007", "BY-4", null, null);
        CounterpartyEntry other = entry("CP-99", "ООО Каппа", "100000009");
        repository.replaceEntries(CLIENT, List.of(paidEarlier, second, other, paidLater, first));

        assertThat(repository.findByUnp(CLIENT, "100000007")).containsExactly(first, second, paidLater, paidEarlier);
        assertThat(repository.findByUnps(CLIENT, List.of("100000007", "100000009")))
                .containsExactly(first, second, other, paidLater, paidEarlier);
        assertThat(repository.findByAccount(CLIENT, "BY-4")).containsExactly(paidLater);
        assertThat(repository.findByAccount(OTHER_CLIENT, "BY-4")).isEmpty();
        assertThat(repository.findByUnp(OTHER_CLIENT, "100000007")).isEmpty();
    }

    @Test
    void storesStateOfIndexAndReplacesItOnNextRefresh() {
        assertThat(repository.findState(CLIENT)).isEmpty();

        repository.saveState(CLIENT, new IndexState(Instant.parse("2026-12-01T10:00:00Z"), 3, false));
        repository.saveState(CLIENT, new IndexState(Instant.parse("2026-12-01T10:05:00Z"), 4, true));

        assertThat(repository.findState(CLIENT))
                .contains(new IndexState(Instant.parse("2026-12-01T10:05:00Z"), 4, true));
        assertThat(repository.findState(OTHER_CLIENT)).isEmpty();
    }

    @Test
    void rejectsEntryThatRefersNeitherToDirectoryNorToPayment() {
        CounterpartyEntry withoutOrigin = new CounterpartyEntry(null, null, "ООО Никто", "100000001", "BY-1", null, null);

        assertThatThrownBy(() -> repository.replaceEntries(CLIENT, List.of(withoutOrigin)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private String planWithoutSequentialScan(String explain) {
        return transaction.execute(status -> {
            jdbc.sql("SET LOCAL enable_seqscan = off").update();
            return String.join(" ", jdbc.sql(explain).query(String.class).list());
        });
    }

    private static CounterpartyEntry entry(String counterpartyId, String name, String unp) {
        return new CounterpartyEntry(counterpartyId, null, name, unp, "BY-" + counterpartyId, "Банк", "BIC");
    }

    /** A unit vector in the plane of the first two dimensions, in the direction of the given point. */
    private static Embedding embedding(double x, double y) {
        double length = Math.sqrt(x * x + y * y);
        List<Float> values = new ArrayList<>(Collections.nCopies(Embedding.DIMENSIONS, 0f));
        values.set(0, (float) (x / length));
        values.set(1, (float) (y / length));
        return new Embedding(values);
    }
}
