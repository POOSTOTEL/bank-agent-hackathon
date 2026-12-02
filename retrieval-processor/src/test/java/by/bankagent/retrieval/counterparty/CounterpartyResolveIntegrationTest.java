package by.bankagent.retrieval.counterparty;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;

import by.bankagent.contracts.bankadapter.Counterparty;
import by.bankagent.contracts.llm.RerankRequest;
import by.bankagent.contracts.retrieval.RetrievalProcessorApi;
import by.bankagent.retrieval.support.BankAdapterStub;
import by.bankagent.retrieval.support.Clients;
import by.bankagent.retrieval.support.IntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class CounterpartyResolveIntegrationTest extends IntegrationTest {

    @BeforeEach
    void describeClients() {
        Clients.describeTo(BANK_ADAPTER);
    }

    @Test
    void findsCounterpartyNamedInAnotherCaseFormAndAsksToChooseBetweenItsTwoAccounts() throws Exception {
        resolve(Clients.NEFTEKHIM, "астре")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.query").value("астре"))
                .andExpect(jsonPath("$.candidates", hasSize(1)))
                .andExpect(jsonPath("$.candidates[0].name").value("ООО АСТРА"))
                .andExpect(jsonPath("$.candidates[0].unp").value(Clients.ASTRA_UNP))
                .andExpect(jsonPath("$.candidates[0].counterpartyId").value("CP-007"))
                .andExpect(jsonPath("$.candidates[0].sourceDocumentId", nullValue()))
                .andExpect(jsonPath("$.candidates[0].score").value(1.0))
                .andExpect(jsonPath("$.candidates[0].matchedBy", contains("TRIGRAM", "VECTOR", "RERANK")))
                .andExpect(jsonPath("$.candidates[0].accounts", hasSize(2)))
                .andExpect(jsonPath("$.candidates[0].accounts[0].account").value(Clients.ASTRA_FIRST_ACCOUNT))
                .andExpect(jsonPath("$.candidates[0].accounts[0].counterpartyId").value("CP-007"))
                .andExpect(jsonPath("$.candidates[0].accounts[0].bankBic").value("BPSBBY2X"))
                .andExpect(jsonPath("$.candidates[0].accounts[1].account").value(Clients.ASTRA_SECOND_ACCOUNT))
                .andExpect(jsonPath("$.candidates[0].accounts[1].counterpartyId").value("CP-016"))
                .andExpect(jsonPath("$.similar", hasSize(0)))
                .andExpect(jsonPath("$.ambiguous").value(true))
                .andExpect(jsonPath("$.degraded").value(false));
    }

    @Test
    void findsCounterpartyDespiteTypo() throws Exception {
        resolve(Clients.VASIN, "Алфе")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidates", hasSize(1)))
                .andExpect(jsonPath("$.candidates[0].name").value("ООО Альфа"))
                .andExpect(jsonPath("$.candidates[0].counterpartyId").value("CP-001"))
                .andExpect(jsonPath("$.candidates[0].score").value(0.75))
                .andExpect(jsonPath("$.candidates[0].accounts", hasSize(1)))
                .andExpect(jsonPath("$.ambiguous").value(false))
                .andExpect(jsonPath("$.degraded").value(false));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Astra", "OOO Astra", "ASTRA LLC"})
    void findsCounterpartyWrittenInLatinLetters(String query) throws Exception {
        resolve(Clients.NEFTEKHIM, query)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidates", hasSize(1)))
                .andExpect(jsonPath("$.candidates[0].name").value("ООО АСТРА"))
                .andExpect(jsonPath("$.candidates[0].score").value(1.0));
    }

    @Test
    void findsCounterpartyByUnpWithoutCallingModels() throws Exception {
        resolve(Clients.NEFTEKHIM, Clients.ASTRA_UNP)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidates", hasSize(1)))
                .andExpect(jsonPath("$.candidates[0].name").value("ООО АСТРА"))
                .andExpect(jsonPath("$.candidates[0].counterpartyId").value("CP-007"))
                .andExpect(jsonPath("$.candidates[0].score").value(1.0))
                .andExpect(jsonPath("$.candidates[0].matchedBy", contains("EXACT_UNP")))
                .andExpect(jsonPath("$.candidates[0].accounts", hasSize(2)))
                .andExpect(jsonPath("$.ambiguous").value(true))
                .andExpect(jsonPath("$.degraded").value(false));

        assertThat(queriesSentToModels()).isZero();
    }

    @Test
    void findsNothingByUnknownUnp() throws Exception {
        resolve(Clients.NEFTEKHIM, "999999999")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidates", hasSize(0)))
                .andExpect(jsonPath("$.similar", hasSize(0)))
                .andExpect(jsonPath("$.ambiguous").value(false));
    }

    @Test
    void findsExactlyTheAccountAskedFor() throws Exception {
        resolve(Clients.NEFTEKHIM, Clients.ASTRA_SECOND_ACCOUNT.toLowerCase())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidates", hasSize(1)))
                .andExpect(jsonPath("$.candidates[0].name").value("ООО АСТРА"))
                .andExpect(jsonPath("$.candidates[0].counterpartyId").value("CP-016"))
                .andExpect(jsonPath("$.candidates[0].matchedBy", contains("EXACT_ACCOUNT")))
                .andExpect(jsonPath("$.candidates[0].accounts", hasSize(1)))
                .andExpect(jsonPath("$.candidates[0].accounts[0].account").value(Clients.ASTRA_SECOND_ACCOUNT))
                .andExpect(jsonPath("$.ambiguous").value(false));

        assertThat(queriesSentToModels()).isZero();
    }

    @Test
    void reportsAmbiguityBetweenTwoLookAlikeNames() throws Exception {
        resolve(Clients.KHMURY, "Вектору")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidates", hasSize(2)))
                .andExpect(jsonPath("$.candidates[0].name").value("ООО Вектор"))
                .andExpect(jsonPath("$.candidates[0].counterpartyId").value("CP-023"))
                .andExpect(jsonPath("$.candidates[0].score").value(1.0))
                .andExpect(jsonPath("$.candidates[0].accounts", hasSize(1)))
                .andExpect(jsonPath("$.candidates[1].name").value("ООО Вектор Плюс"))
                .andExpect(jsonPath("$.candidates[1].counterpartyId").value("CP-024"))
                .andExpect(jsonPath("$.candidates[1].score").value(0.925))
                .andExpect(jsonPath("$.ambiguous").value(true));
    }

    @Test
    void isNotAmbiguousWhenFullNameSinglesOutOneOfLookAlikes() throws Exception {
        resolve(Clients.KHMURY, "ООО Вектор Плюс")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidates", hasSize(1)))
                .andExpect(jsonPath("$.candidates[0].counterpartyId").value("CP-024"))
                .andExpect(jsonPath("$.candidates[0].score").value(1.0))
                .andExpect(jsonPath("$.ambiguous").value(false));
    }

    @Test
    void offersLookAlikesWhenNothingMatches() throws Exception {
        resolve(Clients.VASIN, "ООО Гамбит")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidates", hasSize(0)))
                .andExpect(jsonPath("$.similar", hasSize(1)))
                .andExpect(jsonPath("$.similar[0].name").value("ООО Гамма"))
                .andExpect(jsonPath("$.similar[0].counterpartyId").value("CP-003"))
                .andExpect(jsonPath("$.similar[0].score").value(0.425))
                .andExpect(jsonPath("$.ambiguous").value(false))
                .andExpect(jsonPath("$.degraded").value(false));
    }

    @Test
    void returnsNothingForNameUnlikeAnyCounterparty() throws Exception {
        resolve(Clients.VASIN, "ООО Ромашка")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidates", hasSize(0)))
                .andExpect(jsonPath("$.similar", hasSize(0)))
                .andExpect(jsonPath("$.ambiguous").value(false));
    }

    @Test
    void doesNotSearchInDirectoryOfAnotherClient() throws Exception {
        resolve(Clients.NEFTEKHIM, "астре").andExpect(jsonPath("$.candidates", hasSize(1)));

        resolve(Clients.VASIN, "астре")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidates", hasSize(0)));
        resolve(Clients.VASIN, Clients.ASTRA_UNP).andExpect(jsonPath("$.candidates", hasSize(0)));
        resolve(Clients.VASIN, Clients.ASTRA_FIRST_ACCOUNT).andExpect(jsonPath("$.candidates", hasSize(0)));
    }

    @Test
    void refersRecipientKnownOnlyFromPaymentsByItsLatestDocument() throws Exception {
        resolve(Clients.NEFTEKHIM, "Тете")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidates", hasSize(1)))
                .andExpect(jsonPath("$.candidates[0].name").value("ООО Тета"))
                .andExpect(jsonPath("$.candidates[0].unp").value("200000108"))
                .andExpect(jsonPath("$.candidates[0].counterpartyId", nullValue()))
                .andExpect(jsonPath("$.candidates[0].sourceDocumentId").value(Clients.THETA_LATEST_DOCUMENT))
                .andExpect(jsonPath("$.candidates[0].accounts", hasSize(1)))
                .andExpect(jsonPath("$.candidates[0].accounts[0].account").value(Clients.THETA_ACCOUNT))
                .andExpect(jsonPath("$.candidates[0].accounts[0].counterpartyId", nullValue()))
                .andExpect(jsonPath("$.ambiguous").value(false));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Сигма", "Омега"})
    void doesNotIndexRecipientsOfRejectedDocumentsAndDrafts(String name) throws Exception {
        resolve(Clients.NEFTEKHIM, name)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidates", hasSize(0)));
    }

    @Test
    void findsCounterpartyByMeaningThroughVectorSearchAndRerank() throws Exception {
        LLM_SERVICE.treatAsSameMeaning("связь", "телеком сфера");
        LLM_SERVICE.setRelevance("ООО Телеком Сфера", 0.92);

        resolve(Clients.VASIN, "Связь")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidates", hasSize(1)))
                .andExpect(jsonPath("$.candidates[0].name").value("ООО Телеком Сфера"))
                .andExpect(jsonPath("$.candidates[0].score").value(0.92))
                .andExpect(jsonPath("$.candidates[0].matchedBy", contains("VECTOR", "RERANK")))
                .andExpect(jsonPath("$.ambiguous").value(false))
                .andExpect(jsonPath("$.degraded").value(false));

        assertThat(LLM_SERVICE.rerankRequests()).hasSize(1);
        RerankRequest rerank = LLM_SERVICE.rerankRequests().getFirst();
        assertThat(rerank.query()).isEqualTo("Связь");
        assertThat(rerank.documents()).first().isEqualTo("ООО Телеком Сфера");
        assertThat(rerank.documents()).containsExactlyInAnyOrder(
                "ООО Телеком Сфера", "ООО Альфа", "ООО Бета", "ООО Гамма", "ООО Бизнес-центр Меридиан",
                "Налоговая инспекция Северного района");
    }

    @Test
    void offersVectorNeighbourOnlyAsLookAlikeWhenServiceHasNoReranker() throws Exception {
        LLM_SERVICE.treatAsSameMeaning("связь", "телеком сфера");
        LLM_SERVICE.setRelevance("ООО Телеком Сфера", 0.92);
        LLM_SERVICE.rerankByEmbeddings();

        resolve(Clients.VASIN, "связь")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidates", hasSize(0)))
                .andExpect(jsonPath("$.similar", hasSize(1)))
                .andExpect(jsonPath("$.similar[0].name").value("ООО Телеком Сфера"))
                .andExpect(jsonPath("$.similar[0].matchedBy", contains("VECTOR")))
                .andExpect(jsonPath("$.degraded").value(false));
    }

    @Test
    void searchesByTrigramsOnlyAndMarksAnswerDegradedWhenLlmServiceIsUnavailable() throws Exception {
        LLM_SERVICE.becomeUnavailable();

        resolve(Clients.NEFTEKHIM, "астре")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidates", hasSize(1)))
                .andExpect(jsonPath("$.candidates[0].name").value("ООО АСТРА"))
                .andExpect(jsonPath("$.candidates[0].score").value(1.0))
                .andExpect(jsonPath("$.candidates[0].matchedBy", contains("TRIGRAM")))
                .andExpect(jsonPath("$.candidates[0].accounts", hasSize(2)))
                .andExpect(jsonPath("$.ambiguous").value(true))
                .andExpect(jsonPath("$.degraded").value(true));

        assertThat(LLM_SERVICE.rerankRequests()).isEmpty();
    }

    @Test
    void keepsLookAlikesAndAmbiguityInDegradedMode() throws Exception {
        LLM_SERVICE.becomeUnavailable();

        resolve(Clients.KHMURY, "Вектору")
                .andExpect(jsonPath("$.candidates", hasSize(2)))
                .andExpect(jsonPath("$.ambiguous").value(true))
                .andExpect(jsonPath("$.degraded").value(true));
        resolve(Clients.VASIN, "Гамбит")
                .andExpect(jsonPath("$.candidates", hasSize(0)))
                .andExpect(jsonPath("$.similar[0].name").value("ООО Гамма"))
                .andExpect(jsonPath("$.degraded").value(true));
    }

    @Test
    void marksAnswerDegradedWhenOnlyRerankFails() throws Exception {
        LLM_SERVICE.failRerank();

        resolve(Clients.NEFTEKHIM, "астре")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidates[0].name").value("ООО АСТРА"))
                .andExpect(jsonPath("$.candidates[0].matchedBy", contains("TRIGRAM", "VECTOR")))
                .andExpect(jsonPath("$.degraded").value(true));
    }

    @Test
    void treatsEmbeddingsOfWrongDimensionsAsUnavailableService() throws Exception {
        LLM_SERVICE.returnVectorsOfDimensions(8);

        resolve(Clients.NEFTEKHIM, "астре")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidates[0].name").value("ООО АСТРА"))
                .andExpect(jsonPath("$.candidates[0].matchedBy", contains("TRIGRAM")))
                .andExpect(jsonPath("$.degraded").value(true));
    }

    @Test
    void limitsNumberOfCandidates() throws Exception {
        long client = 2000000099L;
        BANK_ADAPTER.hasDirectory(client,
                BankAdapterStub.counterparty("CP-101", "ООО Вектор Один", "200000201", "BY01BPSB30121962750139600000"),
                BankAdapterStub.counterparty("CP-102", "ООО Вектор Два", "200000202", "BY02BPSB30121962750139610000"),
                BankAdapterStub.counterparty("CP-103", "ООО Вектор Три", "200000203", "BY03BPSB30121962750139620000"),
                BankAdapterStub.counterparty("CP-104", "ООО Вектор Юг", "200000204", "BY04BPSB30121962750139630000"),
                BankAdapterStub.counterparty("CP-105", "ООО Вектор Север", "200000205", "BY05BPSB30121962750139640000"),
                BankAdapterStub.counterparty("CP-106", "ООО Вектор Запад", "200000206", "BY06BPSB30121962750139650000"));
        BANK_ADAPTER.hasPayments(client);

        resolve(client, "Вектор")
                .andExpect(jsonPath("$.candidates", hasSize(5)))
                .andExpect(jsonPath("$.ambiguous").value(true));
        String allCandidates = resolve(client, "Вектор", 20)
                .andExpect(jsonPath("$.candidates", hasSize(6)))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        List<String> bestFirst = JsonPath.read(allCandidates, "$.candidates[*].name");
        resolve(client, "Вектор", 2)
                .andExpect(jsonPath("$.candidates", hasSize(2)))
                .andExpect(jsonPath("$.candidates[0].name").value(bestFirst.get(0)))
                .andExpect(jsonPath("$.candidates[1].name").value(bestFirst.get(1)))
                .andExpect(jsonPath("$.ambiguous").value(true));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"query\": \" \"}", "{\"query\": null}"})
    void listsDirectoryAndPaidRecipientsByNameWhenQueryIsAbsent(String body) throws Exception {
        list(Clients.NEFTEKHIM, body)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidates[*].name", contains("ООО АСТРА", "ООО Каппа", "ООО Омикрон", "ООО Тета")))
                .andExpect(jsonPath("$.candidates[0].counterpartyId").value("CP-007"))
                .andExpect(jsonPath("$.candidates[0].accounts", hasSize(2)))
                .andExpect(jsonPath("$.candidates[1].counterpartyId").value("CP-009"))
                .andExpect(jsonPath("$.candidates[3].counterpartyId", nullValue()))
                .andExpect(jsonPath("$.candidates[3].sourceDocumentId").value(Clients.THETA_LATEST_DOCUMENT))
                .andExpect(jsonPath("$.candidates[0].matchedBy", hasSize(0)))
                .andExpect(jsonPath("$.similar", hasSize(0)))
                .andExpect(jsonPath("$.ambiguous").value(false))
                .andExpect(jsonPath("$.degraded").value(false));
    }

    @Test
    void listsAtMostTwentyCounterpartiesByDefaultAndHonoursLimit() throws Exception {
        long client = 2000000098L;
        Counterparty[] directory = new Counterparty[22];
        for (int number = 0; number < directory.length; number++) {
            directory[number] = BankAdapterStub.counterparty(
                    "CP-2%02d".formatted(number), "ООО Поставщик %02d".formatted(number),
                    "2000003%02d".formatted(number), "BY%02dBPSB30121962750139700000".formatted(number));
        }
        BANK_ADAPTER.hasDirectory(client, directory);
        BANK_ADAPTER.hasPayments(client);

        list(client, "{}")
                .andExpect(jsonPath("$.candidates", hasSize(20)))
                .andExpect(jsonPath("$.candidates[0].name").value("ООО Поставщик 00"))
                .andExpect(jsonPath("$.candidates[19].name").value("ООО Поставщик 19"));
        list(client, "{\"limit\": 2}")
                .andExpect(jsonPath("$.candidates[*].name", contains("ООО Поставщик 00", "ООО Поставщик 01")));
    }

    @Test
    void listsNothingForClientWithoutCounterparties() throws Exception {
        list(Clients.EMPTY, "{}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidates", hasSize(0)))
                .andExpect(jsonPath("$.ambiguous").value(false));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"query\": \"Астра\", \"limit\": 0}", "{\"query\": \"Астра\", \"limit\": 21}", "{\"limit\": 21}"})
    void rejectsInvalidRequest(String body) throws Exception {
        mockMvc.perform(post(RetrievalProcessorApi.RESOLVE_COUNTERPARTIES, Clients.NEFTEKHIM)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.violations", hasSize(1)));
    }

    @Test
    void returnsNothingForQueryWithoutLettersAndDigits() throws Exception {
        resolve(Clients.NEFTEKHIM, "«»")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.candidates", hasSize(0)))
                .andExpect(jsonPath("$.similar", hasSize(0)))
                .andExpect(jsonPath("$.degraded").value(false));
    }

    private int queriesSentToModels() {
        // The first request embeds the names of the directory during the lazy refresh.
        return LLM_SERVICE.embeddedTexts().size() - 1 + LLM_SERVICE.rerankRequests().size();
    }

    private ResultActions resolve(long clientId, String query) throws Exception {
        return mockMvc.perform(post(RetrievalProcessorApi.RESOLVE_COUNTERPARTIES, clientId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"query\": \"%s\"}".formatted(query)));
    }

    private ResultActions list(long clientId, String body) throws Exception {
        return mockMvc.perform(post(RetrievalProcessorApi.RESOLVE_COUNTERPARTIES, clientId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private ResultActions resolve(long clientId, String query, int limit) throws Exception {
        return mockMvc.perform(post(RetrievalProcessorApi.RESOLVE_COUNTERPARTIES, clientId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"query\": \"%s\", \"limit\": %d}".formatted(query, limit)));
    }
}
