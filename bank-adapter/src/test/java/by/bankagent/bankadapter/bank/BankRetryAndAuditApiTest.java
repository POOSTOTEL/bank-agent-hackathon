package by.bankagent.bankadapter.bank;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.ok;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.patchRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.stubbing.Scenario.STARTED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import by.bankagent.bankadapter.support.BankAdapterApiTest;
import by.bankagent.bankadapter.support.BankJson;
import by.bankagent.contracts.audit.AuditEvent;
import by.bankagent.contracts.audit.AuditEventType;
import by.bankagent.contracts.audit.BankApiCallPayload;
import by.bankagent.contracts.common.BankOperation;
import by.bankagent.contracts.common.HeaderNames;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.http.Fault;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class BankRetryAndAuditApiTest extends BankAdapterApiTest {

    private static final String PROFILE_URL = "/internal/v1/clients/" + CLIENT_ID;
    private static final String BANK_PROFILE_URL = "/api/v1/clients/" + CLIENT_ID;
    private static final String BANK_DOCUMENTS_URL = BANK_PROFILE_URL + "/documents";
    private static final long DOCUMENT_ID = 20095400L;
    private static final String FLAKY = "flaky-bank";
    private static final String RECOVERED = "recovered";
    private static final int ATTEMPTS = 3;

    private static final String DRAFT_REQUEST = """
            {"payerAccount": "BY23BPSB30121962750139330010", "amount": "10.00", "purpose": "Оплата",
             "recipient": {"name": "ООО Бета", "unp": "200000102", "account": "BY28BPSB30121962750118273645",
                           "bankName": "Банк", "bankBic": "BPSBBY2X"}}""";

    @Test
    void survivesASingleServerErrorOfTheBankUnnoticedByTheCaller() throws Exception {
        BANK.stubFor(WireMock.get(BANK_PROFILE_URL).inScenario(FLAKY).whenScenarioStateIs(STARTED)
                .willReturn(aResponse().withStatus(500).withBody(BankJson.error(500, "Внутренняя ошибка сервиса ДБО")))
                .willSetStateTo(RECOVERED));
        BANK.stubFor(WireMock.get(BANK_PROFILE_URL).inScenario(FLAKY).whenScenarioStateIs(RECOVERED)
                .willReturn(okJson(BankJson.profile(CLIENT_ID, ACCOUNT))));

        mockMvc.perform(get(PROFILE_URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clientId").value(CLIENT_ID));

        BANK.verify(2, getRequestedFor(urlEqualTo(BANK_PROFILE_URL)));
        List<BankApiCallPayload> calls = audit.bankCalls();
        assertThat(calls).hasSize(2);
        assertCall(calls.get(0), BankOperation.CLIENT_PROFILE, 500, 1, "BANK_UNAVAILABLE");
        assertCall(calls.get(1), BankOperation.CLIENT_PROFILE, 200, 2, null);
    }

    @Test
    void repeatsTheCallAfterABrokenConnection() throws Exception {
        String signUrl = BANK_DOCUMENTS_URL + "/" + DOCUMENT_ID + "/sign";
        BANK.stubFor(WireMock.post(signUrl).inScenario(FLAKY).whenScenarioStateIs(STARTED)
                .willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)).willSetStateTo(RECOVERED));
        BANK.stubFor(WireMock.post(signUrl).inScenario(FLAKY).whenScenarioStateIs(RECOVERED)
                .willReturn(okJson(readyDocument())));

        mockMvc.perform(post(PROFILE_URL + "/payments/" + DOCUMENT_ID + "/signature")
                        .header(HeaderNames.USER_ID, USER_ID)
                        .header(HeaderNames.IDEMPOTENCY_KEY, "intent-17")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"otp\": \"123456\"}"))
                .andExpect(status().isOk());

        List<BankApiCallPayload> calls = audit.bankCalls();
        assertThat(calls).hasSize(2);
        assertCall(calls.get(0), BankOperation.DOCUMENT_SIGN, null, 1, "BANK_UNAVAILABLE");
        assertCall(calls.get(1), BankOperation.DOCUMENT_SIGN, 200, 2, null);
    }

    @Test
    void reportsTheBankUnavailableAfterTheThirdFailedAttempt() throws Exception {
        BANK.stubFor(WireMock.get(BANK_PROFILE_URL).willReturn(aResponse().withStatus(500)
                .withBody(BankJson.error(500, "Внутренняя ошибка сервиса ДБО"))));

        mockMvc.perform(get(PROFILE_URL))
                .andExpect(status().isBadGateway())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("BANK_UNAVAILABLE"))
                .andExpect(jsonPath("$.retryable").value(true))
                .andExpect(jsonPath("$.detail")
                        .value("Банк временно недоступен. Попробуйте повторить запрос через минуту."));

        BANK.verify(ATTEMPTS, getRequestedFor(urlEqualTo(BANK_PROFILE_URL)));
        List<BankApiCallPayload> calls = audit.bankCalls();
        assertThat(calls).hasSize(ATTEMPTS);
        assertThat(calls).extracting(BankApiCallPayload::attempt).containsExactly(1, 2, 3);
        assertThat(calls).extracting(BankApiCallPayload::httpStatus).containsOnly(500);
        assertThat(calls).extracting(BankApiCallPayload::errorCode).containsOnly("BANK_UNAVAILABLE");
    }

    @Test
    void reportsTheBankUnavailableInEnglishOnRequest() throws Exception {
        BANK.stubFor(WireMock.get(BANK_PROFILE_URL).willReturn(aResponse().withStatus(503)));

        mockMvc.perform(get(PROFILE_URL).header(HttpHeaders.ACCEPT_LANGUAGE, "en"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("BANK_UNAVAILABLE"))
                .andExpect(jsonPath("$.detail")
                        .value("The bank is temporarily unavailable. Please try again in a minute."));
    }

    @Test
    void reportsABankTimeoutWhenTheBankItselfAnswersGatewayTimeout() throws Exception {
        BANK.stubFor(WireMock.get(BANK_PROFILE_URL).willReturn(aResponse().withStatus(504)));

        mockMvc.perform(get(PROFILE_URL))
                .andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.code").value("BANK_TIMEOUT"));

        BANK.verify(ATTEMPTS, getRequestedFor(urlEqualTo(BANK_PROFILE_URL)));
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 401, 403, 404, 409, 422})
    void doesNotRepeatAReadTheBankRefused(int bankStatus) throws Exception {
        BANK.stubFor(WireMock.get(BANK_PROFILE_URL).willReturn(aResponse().withStatus(bankStatus)
                .withBody(BankJson.error(bankStatus, "Отказ банка"))));

        mockMvc.perform(get(PROFILE_URL)).andExpect(jsonPath("$.retryable").value(false));

        BANK.verify(1, getRequestedFor(urlEqualTo(BANK_PROFILE_URL)));
        assertThat(audit.bankCalls()).hasSize(1);
        assertThat(audit.bankCalls().getFirst().httpStatus()).isEqualTo(bankStatus);
        assertThat(audit.bankCalls().getFirst().attempt()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(ints = {404, 422})
    void doesNotRepeatAWriteTheBankRefused(int bankStatus) throws Exception {
        stubDraftCreated();
        BANK.stubFor(WireMock.patch(BANK_DOCUMENTS_URL + "/" + DOCUMENT_ID).willReturn(aResponse().withStatus(bankStatus)
                .withBody(BankJson.error(bankStatus, "Отказ банка"))));

        mockMvc.perform(draftRequest()).andExpect(status().is(bankStatus));

        BANK.verify(1, postRequestedFor(urlEqualTo(BANK_DOCUMENTS_URL)));
        BANK.verify(1, patchRequestedFor(urlEqualTo(BANK_DOCUMENTS_URL + "/" + DOCUMENT_ID)));
    }

    @Test
    void repeatsTheCreationOfADraftWithTheSameIdempotencyKey() throws Exception {
        BANK.stubFor(WireMock.post(BANK_DOCUMENTS_URL).inScenario(FLAKY).whenScenarioStateIs(STARTED)
                .willReturn(aResponse().withStatus(500)).willSetStateTo(RECOVERED));
        BANK.stubFor(WireMock.post(BANK_DOCUMENTS_URL).inScenario(FLAKY).whenScenarioStateIs(RECOVERED)
                .willReturn(aResponse().withStatus(201)
                        .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .withBody("{\"id\": " + DOCUMENT_ID + "}")));
        BANK.stubFor(WireMock.patch(BANK_DOCUMENTS_URL + "/" + DOCUMENT_ID).willReturn(okJson(readyDocument())));

        mockMvc.perform(draftRequest())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY_TO_SIGN"));

        var creations = BANK.findAll(postRequestedFor(urlEqualTo(BANK_DOCUMENTS_URL)));
        assertThat(creations).hasSize(2);
        assertThat(creations.get(0).getHeader(HeaderNames.IDEMPOTENCY_KEY))
                .isEqualTo(creations.get(1).getHeader(HeaderNames.IDEMPOTENCY_KEY))
                .matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
        assertThat(audit.bankCalls()).extracting(BankApiCallPayload::operation).containsExactly(
                BankOperation.DOCUMENT_CREATE, BankOperation.DOCUMENT_CREATE, BankOperation.DOCUMENT_FILL);
        assertThat(audit.bankCalls()).extracting(BankApiCallPayload::httpStatus).containsExactly(500, 201, 200);
        assertThat(audit.bankCalls()).extracting(BankApiCallPayload::attempt).containsExactly(1, 2, 1);
    }

    @Test
    void repeatsTheFillingOfADraftAfterAServerError() throws Exception {
        stubDraftCreated();
        BANK.stubFor(WireMock.patch(BANK_DOCUMENTS_URL + "/" + DOCUMENT_ID).inScenario(FLAKY).whenScenarioStateIs(STARTED)
                .willReturn(aResponse().withStatus(500)).willSetStateTo(RECOVERED));
        BANK.stubFor(WireMock.patch(BANK_DOCUMENTS_URL + "/" + DOCUMENT_ID).inScenario(FLAKY).whenScenarioStateIs(RECOVERED)
                .willReturn(okJson(readyDocument())));

        mockMvc.perform(draftRequest()).andExpect(status().isOk());

        BANK.verify(1, postRequestedFor(urlEqualTo(BANK_DOCUMENTS_URL)));
        BANK.verify(2, patchRequestedFor(urlEqualTo(BANK_DOCUMENTS_URL + "/" + DOCUMENT_ID)));
    }

    @Test
    void treatsAnAnswerItCannotReadAsTheBankBeingUnavailable() throws Exception {
        BANK.stubFor(WireMock.get(BANK_PROFILE_URL).willReturn(ok("<html>maintenance</html>")
                .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)));

        mockMvc.perform(get(PROFILE_URL))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("BANK_UNAVAILABLE"));

        BANK.verify(ATTEMPTS, getRequestedFor(urlEqualTo(BANK_PROFILE_URL)));
        assertThat(audit.bankCalls()).hasSize(ATTEMPTS);
        assertThat(audit.bankCalls()).extracting(BankApiCallPayload::errorCode).containsOnly("BANK_UNAVAILABLE");
    }

    @Test
    void writesAnAuditEventForEveryBankMethodWithTheIdentifiersOfTheCall() throws Exception {
        BANK.stubFor(WireMock.get(BANK_PROFILE_URL).willReturn(okJson(BankJson.profile(CLIENT_ID, ACCOUNT))));
        BANK.stubFor(WireMock.get("/api/v1/accounts/" + ACCOUNT + "/balance")
                .willReturn(okJson(BankJson.balance(ACCOUNT, "24950.00"))));

        mockMvc.perform(get(PROFILE_URL + "/balances")
                        .header(HeaderNames.CLIENT_ID, CLIENT_ID)
                        .header(HeaderNames.USER_ID, USER_ID)
                        .header(HeaderNames.CHAT_ID, "chat-17")
                        .header(HeaderNames.TURN_ID, "turn-3"))
                .andExpect(status().isOk());

        List<AuditEvent> events = audit.events();
        assertThat(events).hasSize(2);
        assertThat(events).allSatisfy(event -> {
            assertThat(event.type()).isEqualTo(AuditEventType.BANK_API_CALL);
            assertThat(event.service()).isEqualTo("bank-adapter");
            assertThat(event.occurredAt()).isEqualTo(NOW);
            assertThat(event.clientId()).isEqualTo(CLIENT_ID);
            assertThat(event.userId()).isEqualTo(USER_ID);
            assertThat(event.chatId()).isEqualTo("chat-17");
            assertThat(event.turnId()).isEqualTo("turn-3");
        });
        BankApiCallPayload profileCall = (BankApiCallPayload) events.get(0).payload();
        assertCall(profileCall, BankOperation.CLIENT_PROFILE, 200, 1, null);
        assertThat(profileCall.httpMethod()).isEqualTo("GET");
        assertThat(profileCall.uriTemplate()).isEqualTo("/api/v1/clients/{id}");
        BankApiCallPayload balanceCall = (BankApiCallPayload) events.get(1).payload();
        assertCall(balanceCall, BankOperation.ACCOUNT_BALANCE, 200, 1, null);
        assertThat(balanceCall.uriTemplate()).isEqualTo("/api/v1/accounts/{accountNumber}/balance");
    }

    @Test
    void sendsEveryAttemptWithTheSameRequestId() throws Exception {
        String requestId = "5f0c1d2e-8a4b-4c6d-9e7f-0a1b2c3d4e5f";
        BANK.stubFor(WireMock.get(urlPathEqualTo(BANK_PROFILE_URL)).willReturn(aResponse().withStatus(500)));

        mockMvc.perform(get(PROFILE_URL).header(HeaderNames.REQUEST_ID, requestId))
                .andExpect(status().isBadGateway());

        BANK.verify(ATTEMPTS, anyRequestedFor(anyUrl()).withHeader(HeaderNames.REQUEST_ID, equalTo(requestId)));
    }

    private static void assertCall(
            BankApiCallPayload call, BankOperation operation, Integer httpStatus, int attempt, String errorCode) {
        assertThat(call.operation()).isEqualTo(operation);
        assertThat(call.httpMethod()).isEqualTo(operation.httpMethod());
        assertThat(call.uriTemplate()).isEqualTo(operation.uriTemplate());
        assertThat(call.httpStatus()).isEqualTo(httpStatus);
        assertThat(call.attempt()).isEqualTo(attempt);
        assertThat(call.errorCode()).isEqualTo(errorCode);
        assertThat(call.durationMs()).isNotNegative();
    }

    private static MockHttpServletRequestBuilder draftRequest() {
        return post(PROFILE_URL + "/payment-drafts")
                .header(HeaderNames.USER_ID, USER_ID)
                .header(HeaderNames.IDEMPOTENCY_KEY, "intent-17")
                .contentType(MediaType.APPLICATION_JSON)
                .content(DRAFT_REQUEST);
    }

    private static void stubDraftCreated() {
        BANK.stubFor(WireMock.post(BANK_DOCUMENTS_URL).willReturn(aResponse().withStatus(201)
                .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .withBody("{\"id\": " + DOCUMENT_ID + "}")));
    }

    private static String readyDocument() {
        return BankJson.document(DOCUMENT_ID, 17010, "Готов к подписанию", null, false, """
                {"enumName": "COMMON_COLUMNS_AMOUNT", "value": "10.00"}""");
    }
}
