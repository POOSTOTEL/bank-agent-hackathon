package by.bankagent.retrieval.glossary.infra;

import java.util.List;

import by.bankagent.contracts.retrieval.GlossaryCategory;
import by.bankagent.contracts.retrieval.GlossaryTerm;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class GlossaryRepository {

    private final JdbcClient jdbc;

    public GlossaryRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** The whole glossary: it is a dictionary of hundreds of terms, read in one query. */
    public List<GlossaryTerm> findAll() {
        return jdbc.sql("""
                        SELECT term, canonical, category, language
                        FROM glossary_term
                        ORDER BY language, term_key
                        """)
                .query((row, rowNumber) -> new GlossaryTerm(
                        row.getString("term"),
                        row.getString("canonical"),
                        GlossaryCategory.valueOf(row.getString("category")),
                        row.getString("language")))
                .list();
    }

    public void save(GlossaryTerm term, String termKey) {
        jdbc.sql("""
                        INSERT INTO glossary_term (term, term_key, canonical, category, language)
                        VALUES (:term, :termKey, :canonical, :category, :language)
                        ON CONFLICT (language, term_key) DO UPDATE
                        SET term = EXCLUDED.term, canonical = EXCLUDED.canonical, category = EXCLUDED.category
                        """)
                .param("term", term.term())
                .param("termKey", termKey)
                .param("canonical", term.canonical())
                .param("category", term.category().name())
                .param("language", term.language())
                .update();
    }
}
