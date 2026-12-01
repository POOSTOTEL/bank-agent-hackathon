package by.bankagent.retrieval.counterparty;

import static by.bankagent.retrieval.support.BankAdapterStub.counterparty;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.List;

import by.bankagent.contracts.retrieval.RetrievalProcessorApi;
import by.bankagent.retrieval.support.Clients;
import by.bankagent.retrieval.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class CounterpartyIndexIntegrationTest extends IntegrationTest {

    private static final Duration TTL = Duration.ofMinutes(10);
    private static final Duration EMBEDDING_RETRY_INTERVAL = Duration.ofMinutes(1);
    private static final Duration SECOND = Duration.ofSeconds(1);

    @BeforeEach
    void describeClients() {
        Clients.describeTo(BANK_ADAPTER);
    }

    @Test
    void refreshesIndexOnRequestAndReportsItsSize() throws Exception {
        refresh(Clients.NEFTEKHIM)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clientId").value(Clients.NEFTEKHIM))
                .andExpect(jsonPath("$.entries").value(6))
                .andExpect(jsonPath("$.refreshedAt").value("2026-11-30T22:30:00Z"));

        assertThat(indexedNames(Clients.NEFTEKHIM)).containsExactly(
                "ООО АСТРА", "ООО АСТРА", "ООО Каппа", "ООО Омикрон", "ООО Омикрон", "ООО Тета");
        assertThat(normalizedNames(Clients.NEFTEKHIM)).containsExactly("астра", "каппа", "омикрон", "тета");
    }

    @Test
    void readsPaymentHistoryOfLastYearByDateOfBank() throws Exception {
        refresh(Clients.NEFTEKHIM).andExpect(status().isOk());

        BANK_ADAPTER.verifyPaymentsReadSince(Clients.NEFTEKHIM, "2025-12-01");
    }

    @Test
    void embedsEveryDistinctNameOnce() throws Exception {
        refresh(Clients.NEFTEKHIM).andExpect(status().isOk());

        assertThat(LLM_SERVICE.embeddedTexts()).containsExactly(List.of("астра", "каппа", "омикрон", "тета"));
        assertThat(entriesWithoutEmbedding(Clients.NEFTEKHIM)).isZero();
    }

    @Test
    void buildsIndexOnFirstSearchAndReusesItUntilTimeToLivePasses() throws Exception {
        resolve(Clients.NEFTEKHIM, "астре").andExpect(jsonPath("$.candidates", hasSize(1)));
        assertThat(BANK_ADAPTER.directoryReads(Clients.NEFTEKHIM)).isEqualTo(1);

        clock.advance(TTL.minus(SECOND));
        resolve(Clients.NEFTEKHIM, "каппе").andExpect(jsonPath("$.candidates", hasSize(1)));
        assertThat(BANK_ADAPTER.directoryReads(Clients.NEFTEKHIM)).isEqualTo(1);

        clock.advance(SECOND);
        resolve(Clients.NEFTEKHIM, "каппе").andExpect(jsonPath("$.candidates", hasSize(1)));
        assertThat(BANK_ADAPTER.directoryReads(Clients.NEFTEKHIM)).isEqualTo(2);
    }

    @Test
    void remembersThatClientHasNoCounterparties() throws Exception {
        resolve(Clients.EMPTY, "астре")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidates", hasSize(0)))
                .andExpect(jsonPath("$.similar", hasSize(0)));
        resolve(Clients.EMPTY, "каппе").andExpect(status().isOk());

        assertThat(BANK_ADAPTER.directoryReads(Clients.EMPTY)).isEqualTo(1);
    }

    @Test
    void picksUpChangesOfDirectoryOnRefresh() throws Exception {
        refresh(Clients.KHMURY).andExpect(jsonPath("$.entries").value(2));
        BANK_ADAPTER.hasDirectory(Clients.KHMURY,
                counterparty("CP-023", "ООО Вектор", "200000123", "BY23BPSB30121962750139530000"),
                counterparty("CP-030", "ООО Лямбда", "200000130", "BY30BPSB30121962750139700000"));

        resolve(Clients.KHMURY, "Лямбде").andExpect(jsonPath("$.candidates", hasSize(0)));
        refresh(Clients.KHMURY).andExpect(jsonPath("$.entries").value(2));

        resolve(Clients.KHMURY, "Лямбде")
                .andExpect(jsonPath("$.candidates", hasSize(1)))
                .andExpect(jsonPath("$.candidates[0].counterpartyId").value("CP-030"));
        resolve(Clients.KHMURY, "Вектору")
                .andExpect(jsonPath("$.candidates", hasSize(1)))
                .andExpect(jsonPath("$.candidates[0].name").value("ООО Вектор"))
                .andExpect(jsonPath("$.ambiguous").value(false));
        assertThat(indexedNames(Clients.KHMURY)).containsExactly("ООО Вектор", "ООО Лямбда");
    }

    @Test
    void embedsOnlyNewNamesOnNextRefresh() throws Exception {
        refresh(Clients.KHMURY).andExpect(status().isOk());
        BANK_ADAPTER.hasDirectory(Clients.KHMURY,
                counterparty("CP-023", "ООО Вектор", "200000123", "BY23BPSB30121962750139530000"),
                counterparty("CP-024", "ООО Вектор Плюс Минск", "200000124", "BY24BPSB30121962750139540000"));

        refresh(Clients.KHMURY).andExpect(status().isOk());

        assertThat(LLM_SERVICE.embeddedTexts())
                .containsExactly(List.of("вектор", "вектор плюс"), List.of("вектор плюс минск"));
        assertThat(entriesWithoutEmbedding(Clients.KHMURY)).isZero();
    }

    @Test
    void doesNotTouchIndexOfAnotherClient() throws Exception {
        refresh(Clients.KHMURY).andExpect(status().isOk());
        refresh(Clients.VASIN).andExpect(status().isOk());

        assertThat(indexedNames(Clients.KHMURY)).containsExactly("ООО Вектор", "ООО Вектор Плюс");
        assertThat(indexedNames(Clients.VASIN)).hasSize(6);
    }

    @Test
    void buildsIndexWithoutEmbeddingsWhenLlmServiceIsUnavailableAndEmbedsItSoonAfter() throws Exception {
        LLM_SERVICE.becomeUnavailable();
        resolve(Clients.NEFTEKHIM, "астре")
                .andExpect(jsonPath("$.candidates", hasSize(1)))
                .andExpect(jsonPath("$.degraded").value(true));
        assertThat(entriesWithoutEmbedding(Clients.NEFTEKHIM)).isEqualTo(6);

        LLM_SERVICE.reset();
        clock.advance(EMBEDDING_RETRY_INTERVAL.minus(SECOND));
        resolve(Clients.NEFTEKHIM, "астре")
                .andExpect(jsonPath("$.candidates[0].matchedBy", contains("TRIGRAM", "RERANK")))
                .andExpect(jsonPath("$.degraded").value(false));
        assertThat(BANK_ADAPTER.directoryReads(Clients.NEFTEKHIM)).isEqualTo(1);

        clock.advance(SECOND);
        resolve(Clients.NEFTEKHIM, "астре")
                .andExpect(jsonPath("$.candidates[0].matchedBy", contains("TRIGRAM", "VECTOR", "RERANK")))
                .andExpect(jsonPath("$.degraded").value(false));
        assertThat(BANK_ADAPTER.directoryReads(Clients.NEFTEKHIM)).isEqualTo(2);
        assertThat(entriesWithoutEmbedding(Clients.NEFTEKHIM)).isZero();
    }

    @Test
    void passesOnBankFailureWhenClientHasNoIndexYet() throws Exception {
        BANK_ADAPTER.failsWith(Clients.NEFTEKHIM, 502, "BANK_UNAVAILABLE", true);

        resolve(Clients.NEFTEKHIM, "астре")
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("BANK_UNAVAILABLE"))
                .andExpect(jsonPath("$.detail").value("Текст ошибки от bank-adapter"))
                .andExpect(jsonPath("$.retryable").value(true));
        refresh(Clients.NEFTEKHIM)
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("BANK_UNAVAILABLE"));
        assertThat(indexedNames(Clients.NEFTEKHIM)).isEmpty();
    }

    @Test
    void servesExpiredIndexWhileBankIsTemporarilyUnavailable() throws Exception {
        resolve(Clients.NEFTEKHIM, "астре").andExpect(jsonPath("$.candidates", hasSize(1)));
        clock.advance(TTL);
        BANK_ADAPTER.failsWith(Clients.NEFTEKHIM, 502, "BANK_UNAVAILABLE", true);

        resolve(Clients.NEFTEKHIM, "астре")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidates", hasSize(1)))
                .andExpect(jsonPath("$.candidates[0].name").value("ООО АСТРА"));
    }

    @Test
    void doesNotServeExpiredIndexWhenBankNoLongerKnowsClient() throws Exception {
        resolve(Clients.NEFTEKHIM, "астре").andExpect(jsonPath("$.candidates", hasSize(1)));
        clock.advance(TTL);
        BANK_ADAPTER.failsWith(Clients.NEFTEKHIM, 404, "CLIENT_NOT_FOUND", false);

        resolve(Clients.NEFTEKHIM, "астре")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CLIENT_NOT_FOUND"));
    }

    private ResultActions refresh(long clientId) throws Exception {
        return mockMvc.perform(post(RetrievalProcessorApi.REFRESH_INDEX, clientId));
    }

    private ResultActions resolve(long clientId, String query) throws Exception {
        return mockMvc.perform(post(RetrievalProcessorApi.RESOLVE_COUNTERPARTIES, clientId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"query\": \"%s\"}".formatted(query)));
    }

    private List<String> indexedNames(long clientId) {
        return jdbc.sql("SELECT name FROM counterparty_entry WHERE client_id = :clientId ORDER BY name, account")
                .param("clientId", clientId)
                .query(String.class)
                .list();
    }

    private List<String> normalizedNames(long clientId) {
        return jdbc.sql("""
                        SELECT DISTINCT normalized_name FROM counterparty_entry
                        WHERE client_id = :clientId ORDER BY normalized_name
                        """)
                .param("clientId", clientId)
                .query(String.class)
                .list();
    }

    private int entriesWithoutEmbedding(long clientId) {
        return jdbc.sql("SELECT count(*) FROM counterparty_entry WHERE client_id = :clientId AND embedding IS NULL")
                .param("clientId", clientId)
                .query(Integer.class)
                .single();
    }
}
