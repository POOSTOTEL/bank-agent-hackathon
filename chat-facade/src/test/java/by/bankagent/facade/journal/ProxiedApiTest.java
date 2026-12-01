package by.bankagent.facade.journal;

import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import by.bankagent.facade.support.FacadeIntegrationTest;
import by.bankagent.facade.support.Fixtures;
import com.github.tomakehurst.wiremock.client.WireMock;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

/** The audit journal, model profiles and model comparison are passed through from their owners. */
class ProxiedApiTest extends FacadeIntegrationTest {

    private static final String AUDIT_PAGE = """
            {"items": [{"eventId": "4b2b1d62-b4e9-49c0-867f-902d1bac4746", "occurredAt": "2026-11-23T10:15:00Z",
              "service": "chat-facade", "type": "USER_MESSAGE", "clientId": 2000000020, "userId": 30700047,
              "chatId": "0b9f5a52-3b0e-4e53-9f43-6f1f6a3c2d11", "turnId": null, "traceId": "26b6da145e18b0fc",
              "payload": {"messageId": "m-1", "text": "Сколько денег?", "channel": "TEXT"}}],
             "nextCursor": "c-2"}
            """;
    private static final String PROFILES = """
            {"items": [{"id": "qwen", "model": "qwen3-32b", "toolMode": "NATIVE",
              "inputPricePerMillionTokens": "0.10", "outputPricePerMillionTokens": "0.30", "priceCurrency": "USD"}],
             "defaultProfile": "qwen"}
            """;

    @Test
    void readsTheJournalOfTheClientOfTheSessionOnly() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        AUDIT_SERVICE.stubFor(WireMock.get(urlPathEqualTo("/internal/v1/events")).willReturn(okJson(AUDIT_PAGE)));

        JsonNode page = body(mvc.perform(get("/api/v1/audit/events")
                        .header(HttpHeaders.AUTHORIZATION, authorization)
                        .queryParam("clientId", Long.toString(Fixtures.OTHER_CLIENT_ID))
                        .queryParam("type", "USER_MESSAGE")
                        .queryParam("from", "2026-11-01T00:00:00Z")
                        .queryParam("cursor", "c-1")
                        .queryParam("limit", "20"))
                .andExpect(status().isOk()).andReturn());

        assertConformsTo("AuditEventPage", page);
        assertThat(page.get("nextCursor").asString()).isEqualTo("c-2");
        AUDIT_SERVICE.verify(getRequestedFor(urlPathEqualTo("/internal/v1/events"))
                .withQueryParam("clientId", equalTo(Long.toString(Fixtures.CLIENT_ID)))
                .withQueryParam("type", equalTo("USER_MESSAGE"))
                .withQueryParam("from", equalTo("2026-11-01T00:00:00Z"))
                .withQueryParam("to", absent())
                .withQueryParam("cursor", equalTo("c-1"))
                .withQueryParam("limit", equalTo("20")));
    }

    @Test
    void rejectsUnknownEventTypeAndMalformedMomentNamingTheField() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);

        JsonNode wrongType = body(mvc.perform(get("/api/v1/audit/events")
                        .header(HttpHeaders.AUTHORIZATION, authorization).queryParam("type", "NO_SUCH"))
                .andExpect(status().isUnprocessableContent()).andReturn());
        JsonNode wrongMoment = body(mvc.perform(get("/api/v1/audit/events")
                        .header(HttpHeaders.AUTHORIZATION, authorization).queryParam("to", "вчера"))
                .andExpect(status().isUnprocessableContent()).andReturn());

        assertConformsTo("Problem", wrongType);
        assertThat(wrongType.get("violations").get(0).get("field").asString()).isEqualTo("type");
        assertThat(wrongType.get("violations").get(0).get("message").asString()).isEqualTo("Неизвестный тип события.");
        assertThat(wrongMoment.get("violations").get(0).get("field").asString()).isEqualTo("to");
        assertThat(AUDIT_SERVICE.getAllServeEvents()).isEmpty();
    }

    @Test
    void passesUnavailableJournalOnAsProblem() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        AUDIT_SERVICE.stubFor(WireMock.get(urlPathEqualTo("/internal/v1/events"))
                .willReturn(WireMock.aResponse().withStatus(502).withBody("<html>Bad Gateway</html>")));

        JsonNode problem = body(mvc.perform(get("/api/v1/audit/events").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().is5xxServerError()).andReturn());

        assertConformsTo("Problem", problem);
        assertThat(problem.get("code").asString()).isEqualTo("DEPENDENCY_UNAVAILABLE");
    }

    @Test
    void listsModelProfilesOfTheAgent() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        AGENT.stubFor(WireMock.get(urlEqualTo("/internal/v1/model-profiles")).willReturn(okJson(PROFILES)));

        JsonNode profiles = body(mvc.perform(get("/api/v1/models").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk()).andReturn());

        assertConformsTo("ModelProfileList", profiles);
        assertThat(profiles.get("defaultProfile").asString()).isEqualTo("qwen");
        assertThat(profiles.get("items").get(0).get("inputPricePerMillionTokens").asString()).isEqualTo("0.10");
    }

    @Test
    void startsComparisonRunAndRejectsOneWithoutProfiles() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        AGENT.stubFor(WireMock.post(urlEqualTo("/internal/v1/evals")).willReturn(okJson("""
                {"runId": "run-1", "status": "QUEUED", "profiles": ["qwen"], "scenarioCount": 59,
                 "startedAt": "2026-11-23T10:15:00Z", "finishedAt": null, "results": [], "failureReason": null}
                """)));

        mvc.perform(post("/api/v1/evals").header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"profiles\": []}"))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(post("/api/v1/evals").header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"profiles\": [\"qwen\"]}"))
                .andExpect(status().isAccepted())
                .andExpect(result -> assertConformsTo("EvalRun", body(result)));

        AGENT.verify(1, postRequestedFor(urlEqualTo("/internal/v1/evals")));
        AGENT.verify(postRequestedFor(urlEqualTo("/internal/v1/evals"))
                .withRequestBody(equalToJson("{\"profiles\": [\"qwen\"]}")));
    }
}
