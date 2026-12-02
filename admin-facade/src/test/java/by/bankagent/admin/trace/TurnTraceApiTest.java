package by.bankagent.admin.trace;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import by.bankagent.admin.AdminIntegrationTest;
import by.bankagent.contracts.agent.AgentReply;
import by.bankagent.contracts.agent.StepStatus;
import by.bankagent.contracts.agent.StepType;
import by.bankagent.contracts.agent.TurnStatus;
import by.bankagent.contracts.agent.TurnStep;
import by.bankagent.contracts.audit.AuditEvent;
import by.bankagent.contracts.audit.AuditEventPage;
import by.bankagent.contracts.audit.AuditEventType;
import by.bankagent.contracts.audit.AuditPayload;
import by.bankagent.contracts.audit.BankApiCallPayload;
import by.bankagent.contracts.audit.LlmCallOutcome;
import by.bankagent.contracts.audit.LlmCallPayload;
import by.bankagent.contracts.audit.MessageChannel;
import by.bankagent.contracts.audit.ToolCallPayload;
import by.bankagent.contracts.audit.UserMessagePayload;
import by.bankagent.contracts.common.BankOperation;
import com.github.tomakehurst.wiremock.client.WireMock;
import org.junit.jupiter.api.Test;

class TurnTraceApiTest extends AdminIntegrationTest {

    private static final String TURN_ID = "turn-1";
    private static final String CHAT_ID = "chat-1";
    private static final long CLIENT_ID = 2000000020L;
    private static final Instant T0 = Instant.parse("2026-11-23T10:15:00Z");
    private static final String TRACE = "/api/admin/v1/turns/" + TURN_ID + "/trace";

    @Test
    void assemblesTraceFromStepsAndCallEvents() throws Exception {
        agentKnowsTurn();
        // audit-service answers newest first
        auditHas(
                event(AuditEventType.BANK_API_CALL, 3, BankApiCallPayload.of(BankOperation.ACCOUNT_BALANCE, 200, 40, 1, null)),
                event(AuditEventType.USER_MESSAGE, 2, new UserMessagePayload("m-1", "Сколько денег?", MessageChannel.TEXT)),
                event(AuditEventType.TOOL_CALL, 2, new ToolCallPayload(
                        "s-1", "get_balance", Map.of(), StepStatus.SUCCEEDED, "ok", List.of(), null, 50)),
                event(AuditEventType.LLM_CALL, 1, new LlmCallPayload(
                        "qwen", "qwen3-32b", "system-v3", 100, 20, 900, LlmCallOutcome.TOOL_CALLS, List.of("get_balance"), null)));

        mvc.perform(get(TRACE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.turnId").value(TURN_ID))
                .andExpect(jsonPath("$.chatId").value(CHAT_ID))
                .andExpect(jsonPath("$.clientId").value(CLIENT_ID))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.steps.length()").value(1))
                .andExpect(jsonPath("$.steps[0].tool").value("get_balance"))
                .andExpect(jsonPath("$.auditPending").value(false))
                .andExpect(jsonPath("$.calls.length()").value(3))
                .andExpect(jsonPath("$.calls[0].type").value("LLM_CALL"))
                .andExpect(jsonPath("$.calls[0].payload.model").value("qwen3-32b"))
                .andExpect(jsonPath("$.calls[0].payload.promptVersion").value("system-v3"))
                .andExpect(jsonPath("$.calls[1].type").value("TOOL_CALL"))
                .andExpect(jsonPath("$.calls[2].type").value("BANK_API_CALL"));

        AUDIT_SERVICE.verify(getRequestedFor(urlPathEqualTo("/internal/v1/events"))
                .withQueryParam("turnId", equalTo(TURN_ID))
                .withQueryParam("limit", equalTo("200")));
    }

    @Test
    void marksTraceAuditPendingWhenNoEventsYet() throws Exception {
        agentKnowsTurn();
        auditHas();

        mvc.perform(get(TRACE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.auditPending").value(true))
                .andExpect(jsonPath("$.calls.length()").value(0))
                .andExpect(jsonPath("$.steps.length()").value(1));
    }

    @Test
    void answers404ForUnknownTurn() throws Exception {
        AGENT.stubFor(WireMock.get(urlEqualTo("/internal/v1/turns/" + TURN_ID)).willReturn(aResponse()
                .withStatus(404)
                .withHeader("Content-Type", "application/problem+json")
                .withBody("""
                        {"type": "about:blank", "title": "TURN_NOT_FOUND", "status": 404,
                         "detail": "Ход диалога не найден.", "code": "TURN_NOT_FOUND", "retryable": false}
                        """)));

        mvc.perform(get(TRACE).header("Accept-Language", "ru"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TURN_NOT_FOUND"))
                .andExpect(jsonPath("$.retryable").value(false))
                .andExpect(jsonPath("$.detail").value("Ход диалога не найден. Проверьте идентификатор хода в журнале аудита."));
    }

    private void agentKnowsTurn() {
        TurnStep step = new TurnStep("s-1", 1, StepType.TOOL_CALL, "get_balance", Map.of(), "ok",
                List.of(), StepStatus.SUCCEEDED, null, 50);
        AgentReply reply = new AgentReply(TURN_ID, TurnStatus.COMPLETED, "Баланс 10 BYN", List.of(), List.of(),
                List.of(), List.of(), null, List.of(step), List.of(), "qwen", null, T0);
        AGENT.stubFor(WireMock.get(urlEqualTo("/internal/v1/turns/" + TURN_ID))
                .willReturn(okJson(json.writeValueAsString(reply))));
    }

    private void auditHas(AuditEvent... newestFirst) {
        AUDIT_SERVICE.stubFor(WireMock.get(urlPathEqualTo("/internal/v1/events"))
                .willReturn(okJson(json.writeValueAsString(new AuditEventPage(List.of(newestFirst), null)))));
    }

    private static AuditEvent event(AuditEventType type, int secondsAfterStart, AuditPayload payload) {
        return new AuditEvent("00000000-0000-0000-0000-00000000000" + secondsAfterStart + type.ordinal(),
                T0.plusSeconds(secondsAfterStart), "agent-processor", type, CLIENT_ID, null, CHAT_ID, TURN_ID, "trace-1", payload);
    }
}
