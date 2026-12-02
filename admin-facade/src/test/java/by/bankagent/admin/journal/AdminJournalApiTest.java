package by.bankagent.admin.journal;

import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import by.bankagent.admin.AdminIntegrationTest;
import com.github.tomakehurst.wiremock.client.WireMock;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

class AdminJournalApiTest extends AdminIntegrationTest {

    private static final String EVENTS = "/api/admin/v1/audit/events";
    private static final String DOWNSTREAM_EVENTS = "/internal/v1/events";
    private static final String PAGE = """
            {"items": [{"eventId": "4b2b1d62-b4e9-49c0-867f-902d1bac4746", "occurredAt": "2026-11-23T10:15:00Z",
              "service": "chat-facade", "type": "USER_MESSAGE", "clientId": 2000000020, "userId": 30700047,
              "chatId": "chat-1", "turnId": null, "traceId": "26b6da145e18b0fc",
              "payload": {"messageId": "m-1", "text": "Сколько денег?", "channel": "TEXT"}}],
             "nextCursor": "c-2"}
            """;

    @Test
    void readsJournalOfAllClientsWithoutClientFilter() throws Exception {
        AUDIT_SERVICE.stubFor(WireMock.get(urlPathEqualTo(DOWNSTREAM_EVENTS)).willReturn(okJson(PAGE)));

        mvc.perform(get(EVENTS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].clientId").value(2000000020L))
                .andExpect(jsonPath("$.nextCursor").value("c-2"));

        AUDIT_SERVICE.verify(getRequestedFor(urlPathEqualTo(DOWNSTREAM_EVENTS))
                .withQueryParam("clientId", absent())
                .withQueryParam("limit", equalTo("50")));
    }

    @Test
    void passesEveryFilterThrough() throws Exception {
        AUDIT_SERVICE.stubFor(WireMock.get(urlPathEqualTo(DOWNSTREAM_EVENTS)).willReturn(okJson(PAGE)));

        mvc.perform(get(EVENTS)
                        .queryParam("clientId", "2000000020")
                        .queryParam("chatId", "chat-1")
                        .queryParam("turnId", "turn-1")
                        .queryParam("type", "LLM_CALL")
                        .queryParam("from", "2026-11-01T00:00:00Z")
                        .queryParam("to", "2026-11-30T00:00:00Z")
                        .queryParam("traceId", "26b6da145e18b0fc")
                        .queryParam("cursor", "c-1")
                        .queryParam("limit", "20"))
                .andExpect(status().isOk());

        AUDIT_SERVICE.verify(getRequestedFor(urlPathEqualTo(DOWNSTREAM_EVENTS))
                .withQueryParam("clientId", equalTo("2000000020"))
                .withQueryParam("chatId", equalTo("chat-1"))
                .withQueryParam("turnId", equalTo("turn-1"))
                .withQueryParam("type", equalTo("LLM_CALL"))
                .withQueryParam("from", equalTo("2026-11-01T00:00:00Z"))
                .withQueryParam("to", equalTo("2026-11-30T00:00:00Z"))
                .withQueryParam("traceId", equalTo("26b6da145e18b0fc"))
                .withQueryParam("cursor", equalTo("c-1"))
                .withQueryParam("limit", equalTo("20")));
    }

    @Test
    void acceptsLimitOfTwoHundred() throws Exception {
        AUDIT_SERVICE.stubFor(WireMock.get(urlPathEqualTo(DOWNSTREAM_EVENTS)).willReturn(okJson(PAGE)));

        mvc.perform(get(EVENTS).queryParam("limit", "200")).andExpect(status().isOk());
    }

    @Test
    void rejectsLimitAboveTwoHundred() throws Exception {
        mvc.perform(get(EVENTS).queryParam("limit", "201"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        AUDIT_SERVICE.verify(0, getRequestedFor(urlPathEqualTo(DOWNSTREAM_EVENTS)));
    }

    @Test
    void rejectsUnknownEventType() throws Exception {
        mvc.perform(get(EVENTS).queryParam("type", "NO_SUCH").header(HttpHeaders.ACCEPT_LANGUAGE, "ru"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.violations[0].field").value("type"))
                .andExpect(jsonPath("$.violations[0].message").value("Неизвестный тип события."));

        AUDIT_SERVICE.verify(0, getRequestedFor(urlPathEqualTo(DOWNSTREAM_EVENTS)));
    }

    @Test
    void rejectsMalformedMomentNamingTheField() throws Exception {
        mvc.perform(get(EVENTS).queryParam("to", "вчера"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.violations[0].field").value("to"));
    }
}
