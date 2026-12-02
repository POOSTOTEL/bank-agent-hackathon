package by.bankagent.facade.session;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import by.bankagent.facade.support.FacadeIntegrationTest;
import by.bankagent.facade.support.Fixtures;
import by.bankagent.facade.support.TestEnvironment;
import com.github.tomakehurst.wiremock.client.WireMock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;

class SessionApiTest extends FacadeIntegrationTest {

    private static final String REQUEST_ID = "5f0c1d2e-8a4b-4c6d-9e7f-0a1b2c3d4e5f";
    private static final Duration IDLE_TIMEOUT = Duration.ofMinutes(10);

    @Test
    void listsConfiguredDemoClientsThatTheBankKnows() throws Exception {
        JsonNode clients = body(mvc.perform(get("/api/v1/demo/clients")).andExpect(status().isOk()).andReturn());

        assertConformsTo("DemoClientList", clients);
        assertThat(clients.get("items")).hasSize(2);
        JsonNode first = clients.get("items").get(0);
        assertThat(first.get("clientId").asLong()).isEqualTo(Fixtures.CLIENT_ID);
        assertThat(first.get("name").asString()).isEqualTo("ИП Васин");
        assertThat(first.get("unp").asString()).isEqualTo("190000020");
        assertThat(first.get("type").asString()).isEqualTo("SOLE_PROPRIETOR");
        assertThat(first.get("accountCount").asInt()).isEqualTo(2);
        assertThat(clients.get("items").get(1).get("clientId").asLong()).isEqualTo(Fixtures.OTHER_CLIENT_ID);
    }

    @Test
    void readsEachDemoProfileOnBehalfOfThatClient() throws Exception {
        mvc.perform(get("/api/v1/demo/clients")).andExpect(status().isOk());

        BANK_ADAPTER.verify(getRequestedFor(urlEqualTo("/internal/v1/clients/" + Fixtures.OTHER_CLIENT_ID))
                .withHeader("X-Client-Id", equalTo(Long.toString(Fixtures.OTHER_CLIENT_ID)))
                .withHeader("X-User-Id", equalTo(Long.toString(Fixtures.DEMO_USER_ID))));
    }

    @Test
    void reportsBankFailureOfTheDemoListAsProblem() throws Exception {
        BANK_ADAPTER.stubFor(WireMock.get(urlEqualTo("/internal/v1/clients/" + Fixtures.CLIENT_ID))
                .willReturn(problem(502, "BANK_UNAVAILABLE", "Банк временно недоступен.", true)));

        mvc.perform(get("/api/v1/demo/clients"))
                .andExpect(status().isBadGateway())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("BANK_UNAVAILABLE"))
                .andExpect(jsonPath("$.detail").value("Банк временно недоступен."))
                .andExpect(jsonPath("$.retryable").value(true));
    }

    @Test
    void opensSessionForDemoClientWithTheConfiguredBankUser() throws Exception {
        clock.setTo(Instant.parse("2026-11-23T10:00:00Z"));

        JsonNode session = body(mvc.perform(post("/api/v1/sessions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\": " + Fixtures.CLIENT_ID + "}"))
                .andExpect(status().isCreated())
                .andReturn());

        assertConformsTo("Session", session);
        assertThat(session.get("clientId").asLong()).isEqualTo(Fixtures.CLIENT_ID);
        assertThat(session.get("userId").asLong()).isEqualTo(Fixtures.DEMO_USER_ID);
        assertThat(session.get("clientName").asString()).isEqualTo("ИП Васин");
        assertThat(Duration.between(Instant.parse("2026-11-23T10:00:00Z"), Instant.parse(session.get("expiresAt").asString())))
                .isBetween(Duration.ofHours(12).minusSeconds(2), Duration.ofHours(12));
    }

    @Test
    void refusesSessionForClientOutsideTheDemoList() throws Exception {
        mvc.perform(post("/api/v1/sessions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\": 2000000030}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CLIENT_NOT_FOUND"))
                .andExpect(jsonPath("$.detail").value("Клиент не найден в банке."));

        BANK_ADAPTER.verify(0, getRequestedFor(urlEqualTo("/internal/v1/clients/2000000030")));
    }

    @Test
    void rejectsSessionRequestWithoutClient() throws Exception {
        JsonNode problem = body(mvc.perform(post("/api/v1/sessions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnprocessableContent())
                .andReturn());

        assertConformsTo("Problem", problem);
        assertThat(problem.get("code").asString()).isEqualTo("VALIDATION_FAILED");
        assertThat(problem.get("violations").get(0).get("field").asString()).isEqualTo("clientId");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/v1/chats", "/api/v1/overview", "/api/v1/payment-intents/intent-1",
            "/api/v1/chats/0b9f5a52-3b0e-4e53-9f43-6f1f6a3c2d11/messages"})
    void rejectsRequestWithoutToken(String path) throws Exception {
        JsonNode problem = body(mvc.perform(get(path)).andExpect(status().isUnauthorized()).andReturn());

        assertConformsTo("Problem", problem);
        assertThat(problem.get("code").asString()).isEqualTo("UNAUTHORIZED");
        assertThat(problem.get("detail").asString()).isEqualTo("Сессия не найдена или истекла. Войдите заново.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/audit/events", "/api/v1/models", "/api/v1/evals"})
    void adminEndpointsAreNotServedByClientFacade(String path) throws Exception {
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, signIn(Fixtures.CLIENT_ID)))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectsModifyingRequestsWithoutToken() throws Exception {
        for (String path : List.of("/api/v1/chats", "/api/v1/payment-intents/intent-1/confirm",
                "/api/v1/payment-intents/intent-1/cancel",
                "/api/v1/chats/0b9f5a52-3b0e-4e53-9f43-6f1f6a3c2d11/messages")) {
            mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        }
        mvc.perform(post("/api/v1/chats/0b9f5a52-3b0e-4e53-9f43-6f1f6a3c2d11/voice")
                        .contentType("audio/webm").content(new byte[] {1, 2, 3}))
                .andExpect(status().isUnauthorized());
        assertThat(PAYMENTS.getAllServeEvents()).isEmpty();
        assertThat(AGENT.getAllServeEvents()).isEmpty();
    }

    @Test
    void rejectsTokenChangedAfterIssue() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String forged = authorization.replace(Long.toString(Fixtures.CLIENT_ID), Long.toString(Fixtures.OTHER_CLIENT_ID));

        mvc.perform(get("/api/v1/chats").header(HttpHeaders.AUTHORIZATION, forged))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/chats").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk());
    }

    @Test
    void rejectsTokenAfterItsLifetime() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);

        clock.advance(Duration.ofHours(12).plusSeconds(1));

        mvc.perform(get("/api/v1/chats").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void answersErrorsInEnglishWhenAsked() throws Exception {
        mvc.perform(get("/api/v1/chats").header(HttpHeaders.ACCEPT_LANGUAGE, "en"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("The session was not found or has expired. Please sign in again."));
    }

    @Test
    void returnsRequestIdAndCreatesOneWhenItIsNotUuid() throws Exception {
        mvc.perform(get("/api/v1/demo/clients").header("X-Request-ID", REQUEST_ID))
                .andExpect(header().string("X-Request-ID", REQUEST_ID));

        String created = mvc.perform(get("/api/v1/demo/clients").header("X-Request-ID", "not-a-uuid"))
                .andReturn().getResponse().getHeader("X-Request-ID");
        assertThat(created).matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}");
    }

    @Test
    void doesNotPassClientIdentifiersSentByTheBrowserToOtherServices() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        BANK_ADAPTER.stubFor(WireMock.get(WireMock.urlPathMatching("/internal/v1/clients/.*/(balances|payments)"))
                .willReturn(problem(502, "BANK_UNAVAILABLE", "Банк временно недоступен.", true)));

        mvc.perform(get("/api/v1/overview")
                        .header(HttpHeaders.AUTHORIZATION, authorization)
                        .header("X-Client-Id", Fixtures.OTHER_CLIENT_ID)
                        .header("X-Chat-Id", "chat-of-somebody-else"))
                .andExpect(status().isOk());

        BANK_ADAPTER.verify(getRequestedFor(urlEqualTo("/internal/v1/clients/" + Fixtures.CLIENT_ID + "/balances"))
                .withHeader("X-Client-Id", equalTo(Long.toString(Fixtures.CLIENT_ID)))
                .withoutHeader("X-Chat-Id"));
    }

    @Test
    void marksClientOfAnActiveSessionAsBusy() throws Exception {
        signIn(Fixtures.CLIENT_ID);

        JsonNode clients = body(mvc.perform(get("/api/v1/demo/clients")).andExpect(status().isOk()).andReturn());

        assertConformsTo("DemoClientList", clients);
        assertThat(clients.get("items").get(0).get("busy").asBoolean()).isTrue();
        assertThat(clients.get("items").get(1).get("busy").asBoolean()).isFalse();
    }

    @Test
    void refusesSignInAsClientAnotherSessionWorksWith() throws Exception {
        signIn(Fixtures.CLIENT_ID);
        clock.advance(IDLE_TIMEOUT.minusSeconds(1));

        JsonNode problem = body(openSession(Fixtures.CLIENT_ID).andExpect(status().isConflict()).andReturn());

        assertConformsTo("Problem", problem);
        assertThat(problem.get("code").asString()).isEqualTo("CLIENT_BUSY");
        assertThat(problem.get("detail").asString())
                .isEqualTo("С этим клиентом сейчас работает другой участник. Выберите другого клиента из списка.");
        assertThat(problem.get("retryable").asBoolean()).isFalse();
    }

    @Test
    void everyRequestOfTheSessionKeepsItsClientBusy() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        clock.advance(IDLE_TIMEOUT.minusSeconds(1));
        mvc.perform(get("/api/v1/chats").header(HttpHeaders.AUTHORIZATION, authorization)).andExpect(status().isOk());
        clock.advance(IDLE_TIMEOUT.minusSeconds(1));

        openSession(Fixtures.CLIENT_ID).andExpect(status().isConflict());
    }

    @Test
    void givesClientOfIdleSessionToNextSignInAndEndsTheIdleSession() throws Exception {
        String idle = signIn(Fixtures.CLIENT_ID);
        clock.advance(IDLE_TIMEOUT);

        String next = signIn(Fixtures.CLIENT_ID);

        mvc.perform(get("/api/v1/chats").header(HttpHeaders.AUTHORIZATION, idle))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(get("/api/v1/chats").header(HttpHeaders.AUTHORIZATION, next)).andExpect(status().isOk());
    }

    @Test
    void idleSessionContinuesWhileNobodyTookItsClient() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        clock.advance(IDLE_TIMEOUT.plusMinutes(5));

        mvc.perform(get("/api/v1/chats").header(HttpHeaders.AUTHORIZATION, authorization)).andExpect(status().isOk());

        openSession(Fixtures.CLIENT_ID).andExpect(status().isConflict());
    }

    @Test
    void refusesSignInBeyondTheLimitOfActiveSessions() throws Exception {
        BANK_ADAPTER.stubFor(WireMock.get(urlEqualTo("/internal/v1/clients/" + Fixtures.UNKNOWN_TO_BANK_CLIENT_ID))
                .willReturn(WireMock.okJson(json.writeValueAsString(
                        Fixtures.profile(Fixtures.UNKNOWN_TO_BANK_CLIENT_ID, "ИП Третий")))));
        signIn(Fixtures.CLIENT_ID);
        signIn(Fixtures.OTHER_CLIENT_ID);

        JsonNode problem = body(openSession(Fixtures.UNKNOWN_TO_BANK_CLIENT_ID)
                .andExpect(status().isServiceUnavailable()).andReturn());

        assertConformsTo("Problem", problem);
        assertThat(problem.get("code").asString()).isEqualTo("SESSION_LIMIT_REACHED");
        assertThat(problem.get("detail").asString()).isEqualTo("Со стендом сейчас работают "
                + TestEnvironment.MAX_SESSIONS + " человек - это предел демо. Попробуйте войти через пару минут.");
        assertThat(problem.get("retryable").asBoolean()).isTrue();
    }

    @Test
    void idleSessionsDoNotCountTowardsTheLimit() throws Exception {
        BANK_ADAPTER.stubFor(WireMock.get(urlEqualTo("/internal/v1/clients/" + Fixtures.UNKNOWN_TO_BANK_CLIENT_ID))
                .willReturn(WireMock.okJson(json.writeValueAsString(
                        Fixtures.profile(Fixtures.UNKNOWN_TO_BANK_CLIENT_ID, "ИП Третий")))));
        signIn(Fixtures.CLIENT_ID);
        clock.advance(IDLE_TIMEOUT);
        signIn(Fixtures.OTHER_CLIENT_ID);

        openSession(Fixtures.UNKNOWN_TO_BANK_CLIENT_ID).andExpect(status().isCreated());
    }

    @Test
    void signOutFreesTheClientAndEndsTheSession() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);

        mvc.perform(delete("/api/v1/sessions/current").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/chats").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isUnauthorized());
        openSession(Fixtures.CLIENT_ID).andExpect(status().isCreated());
    }

    @Test
    void refusesSignOutWithoutToken() throws Exception {
        mvc.perform(delete("/api/v1/sessions/current")).andExpect(status().isUnauthorized());
    }

    private ResultActions openSession(long clientId) throws Exception {
        return mvc.perform(post("/api/v1/sessions")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"clientId\": " + clientId + "}"));
    }
}
