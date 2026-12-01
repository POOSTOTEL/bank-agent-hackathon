package by.bankagent.retrieval.glossary;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import by.bankagent.contracts.retrieval.RetrievalProcessorApi;
import by.bankagent.retrieval.support.IntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class GlossaryIntegrationTest extends IntegrationTest {

    @AfterEach
    void restoreGlossaryOfMigrations() {
        jdbc.sql("DELETE FROM glossary_term WHERE term_key IN ('кэш', 'cash')").update();
        jdbc.sql("""
                UPDATE glossary_term SET term = 'нал', canonical = 'наличные деньги', category = 'JARGON'
                WHERE term_key = 'нал' AND language = 'ru'
                """).update();
    }

    @Test
    void startsWithGlossaryOfPaymentJargon() throws Exception {
        mockMvc.perform(get(RetrievalProcessorApi.GLOSSARY_TERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(greaterThanOrEqualTo(80))))
                .andExpect(jsonPath("$.items[*].term", hasItems(
                        "платёжка", "контра", "р/с", "безнал", "зп", "упрощёнка", "нал", "эквайринг", "выписка",
                        "ндс", "единый налог", "фсзн", "закинь", "скинь", "кинь на счёт", "в прошлом месяце",
                        "с начала года")))
                .andExpect(jsonPath("$.items[?(@.term == 'платёжка')].canonical", contains("платёжное поручение")))
                .andExpect(jsonPath("$.items[?(@.term == 'платёжка')].category", contains("JARGON")))
                .andExpect(jsonPath("$.items[?(@.term == 'платёжка')].language", contains("ru")))
                .andExpect(jsonPath("$.items[?(@.term == 'зп')].category", contains("ABBREVIATION")))
                .andExpect(jsonPath("$.items[?(@.term == 'закинь')].category", contains("COMMAND")))
                .andExpect(jsonPath("$.items[?(@.term == 'с начала года')].category", contains("PERIOD")));
    }

    @Test
    void expandsJargonOfUserText() throws Exception {
        normalize("Закинь Бете пять тысяч по платёжке, как в прошлом месяце")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.originalText").value("Закинь Бете пять тысяч по платёжке, как в прошлом месяце"))
                .andExpect(jsonPath("$.normalizedText").value(
                        "Переведи Бете пять тысяч по платёжное поручение, как за предыдущий календарный месяц"))
                .andExpect(jsonPath("$.terms", hasSize(3)))
                .andExpect(jsonPath("$.terms[0].matchedText").value("Закинь"))
                .andExpect(jsonPath("$.terms[0].term").value("закинь"))
                .andExpect(jsonPath("$.terms[0].canonical").value("переведи"))
                .andExpect(jsonPath("$.terms[0].category").value("COMMAND"))
                .andExpect(jsonPath("$.terms[1].matchedText").value("платёжке"))
                .andExpect(jsonPath("$.terms[1].term").value("платёжка"))
                .andExpect(jsonPath("$.terms[2].matchedText").value("в прошлом месяце"))
                .andExpect(jsonPath("$.terms[2].category").value("PERIOD"));
    }

    @Test
    void leavesTextWithoutJargonUnchanged() throws Exception {
        normalize("Сколько у меня сейчас на счетах?")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.normalizedText").value("Сколько у меня сейчас на счетах?"))
                .andExpect(jsonPath("$.terms", hasSize(0)));
    }

    @Test
    void rejectsBlankText() throws Exception {
        normalize("  ")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.violations[0].field").value("text"));
    }

    @Test
    void addsTermsAndUsesThemAtOnce() throws Exception {
        save("""
                {"items": [
                  {"term": "  Кэш ", "canonical": "наличные   деньги", "category": "JARGON", "language": "RU"},
                  {"term": "cash", "canonical": "наличные деньги", "category": "JARGON", "language": "en"}
                ]}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.items[0].term").value("Кэш"))
                .andExpect(jsonPath("$.items[0].canonical").value("наличные деньги"))
                .andExpect(jsonPath("$.items[0].category").value("JARGON"))
                .andExpect(jsonPath("$.items[0].language").value("ru"))
                .andExpect(jsonPath("$.items[1].term").value("cash"));

        mockMvc.perform(get(RetrievalProcessorApi.GLOSSARY_TERMS))
                .andExpect(jsonPath("$.items[?(@.term == 'Кэш')].canonical", contains("наличные деньги")))
                .andExpect(jsonPath("$.items[?(@.term == 'cash')].language", contains("en")));
        normalize("оплатил кэшем")
                .andExpect(jsonPath("$.normalizedText").value("оплатил наличные деньги"))
                .andExpect(jsonPath("$.terms[0].term").value("Кэш"));
    }

    @Test
    void replacesKnownTermOfTheSameLanguageIgnoringCase() throws Exception {
        save("""
                {"items": [
                  {"term": "НАЛ", "canonical": "наличные", "category": "ABBREVIATION", "language": "ru"}
                ]}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)));

        mockMvc.perform(get(RetrievalProcessorApi.GLOSSARY_TERMS))
                .andExpect(jsonPath("$.items[?(@.term == 'НАЛ')].canonical", contains("наличные")))
                .andExpect(jsonPath("$.items[?(@.term == 'НАЛ')].category", contains("ABBREVIATION")))
                .andExpect(jsonPath("$.items[?(@.term == 'нал')]", hasSize(0)));
    }

    @Test
    void keepsLastOfTermsRepeatedInOneRequest() throws Exception {
        save("""
                {"items": [
                  {"term": "кэш", "canonical": "первое", "category": "JARGON", "language": "ru"},
                  {"term": "КЭШ", "canonical": "второе", "category": "JARGON", "language": "ru"}
                ]}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].term").value("КЭШ"))
                .andExpect(jsonPath("$.items[0].canonical").value("второе"));

        mockMvc.perform(get(RetrievalProcessorApi.GLOSSARY_TERMS))
                .andExpect(jsonPath("$.items[?(@.term == 'КЭШ')].canonical", contains("второе")));
    }

    @Test
    void rejectsTermWithoutCanonicalFormOrCategory() throws Exception {
        save("""
                {"items": [
                  {"term": "кэш", "canonical": " ", "category": "JARGON", "language": "ru"}
                ]}
                """)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.violations[0].field").value("items[0].canonical"));
        save("""
                {"items": [
                  {"term": "кэш", "canonical": "наличные", "language": "ru"}
                ]}
                """)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.violations[0].field").value("items[0].category"));
    }

    private ResultActions normalize(String text) throws Exception {
        return mockMvc.perform(post(RetrievalProcessorApi.NORMALIZE_TEXT)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"text\": \"%s\"}".formatted(text)));
    }

    private ResultActions save(String body) throws Exception {
        return mockMvc.perform(put(RetrievalProcessorApi.GLOSSARY_TERMS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }
}
