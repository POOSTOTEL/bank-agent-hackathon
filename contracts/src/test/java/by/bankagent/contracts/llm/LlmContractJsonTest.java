package by.bankagent.contracts.llm;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import by.bankagent.contracts.common.Assumption;
import by.bankagent.contracts.common.DataGap;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class LlmContractJsonTest {

    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test
    void readsAToolCallStepWithoutFinalAnswer() {
        String json = """
                {"toolCalls": [{"id": "call_1", "name": "find_payments",
                                "arguments": {"counterparty": "Альфа", "limit": 1, "dateFrom": null}}],
                 "final": null,
                 "usage": {"profile": "default", "model": "deepseek", "promptVersion": "agent_system_v1",
                           "promptTokens": 812, "completionTokens": 24, "latencyMs": 950},
                 "rawResponse": "{}"}
                """;

        AgentStepResponse response = mapper.readValue(json, AgentStepResponse.class);

        assertThat(response.finalAnswer()).isNull();
        assertThat(response.toolCalls()).singleElement().satisfies(call -> {
            assertThat(call.id()).isEqualTo("call_1");
            assertThat(call.name()).isEqualTo("find_payments");
            assertThat(call.arguments())
                    .containsEntry("counterparty", "Альфа")
                    .containsEntry("limit", 1)
                    .containsEntry("dateFrom", null);
        });
        assertThat(response.usage()).isEqualTo(new LlmUsage("default", "deepseek", "agent_system_v1", 812, 24, 950L));
    }

    @Test
    void readsAFinalAnswerWithOmittedLists() {
        String json = """
                {"final": {"kind": "CLARIFICATION", "text": "Укажите сумму", "missing": ["сумма"],
                           "reason": "Без суммы платёж не подготовить"},
                 "usage": {"profile": "stub", "model": "stub", "promptVersion": "agent_system_v1",
                           "promptTokens": 0, "completionTokens": 0, "latencyMs": 1},
                 "rawResponse": null}
                """;

        AgentStepResponse response = mapper.readValue(json, AgentStepResponse.class);

        assertThat(response.toolCalls()).isEmpty();
        assertThat(response.finalAnswer()).isEqualTo(new FinalAnswer(
                FinalKind.CLARIFICATION, "Укажите сумму", List.of(), List.of(), List.of(), List.of("сумма"),
                "Без суммы платёж не подготовить"));
    }

    @Test
    void writesTheFinalAnswerUnderTheNameFinal() {
        FinalAnswer answer = new FinalAnswer(
                FinalKind.ANSWER,
                "Хватит",
                List.of(new LlmFact("Остаток 100.00 BYN", "call_1")),
                List.of(new Assumption("Аренда повторится", "три месяца подряд", "сумма может отличаться")),
                List.of(new DataGap("Нет поступлений", "не учтены")),
                List.of(),
                null);
        AgentStepResponse response = new AgentStepResponse(
                List.of(), answer, new LlmUsage("default", "m", "agent_system_v1", 1, 2, 3L), null);

        JsonNode json = mapper.readTree(mapper.writeValueAsString(response));

        assertThat(json.has("finalAnswer")).isFalse();
        assertThat(json.get("final").get("kind").asString()).isEqualTo("ANSWER");
        assertThat(json.get("final").get("facts").get(0).get("stepId").asString()).isEqualTo("call_1");
        assertThat(json.get("toolCalls").isEmpty()).isTrue();
        assertThat(mapper.readValue(json.toString(), AgentStepResponse.class)).isEqualTo(response);
    }

    @Test
    void writesTheStepRequestInCamelCaseWithIsoDates() {
        AgentStepRequest request = new AgentStepRequest(
                null,
                List.of(new LlmMessage(LlmRole.USER, "Да", null, null)),
                List.of(new ToolDefinition("get_balances", "Остатки по счетам", Map.of("type", "object"))),
                new StepContext(
                        LocalDate.of(2026, 12, 1),
                        "ru",
                        "ИП Васин",
                        List.of(new GlossaryHint("платёжка", "платёжное поручение")),
                        new PendingPaymentContext("intent-1", Instant.parse("2026-12-01T10:05:00Z"))));

        JsonNode json = mapper.readTree(mapper.writeValueAsString(request));

        assertThat(json.get("messages").get(0).get("role").asString()).isEqualTo("USER");
        assertThat(json.get("messages").get(0).get("toolCalls").isEmpty()).isTrue();
        assertThat(json.get("tools").get(0).get("parameters").get("type").asString()).isEqualTo("object");
        assertThat(json.get("context").get("currentDate").asString()).isEqualTo("2026-12-01");
        assertThat(json.get("context").get("pendingPayment").get("expiresAt").asString())
                .isEqualTo("2026-12-01T10:05:00Z");
        assertThat(json.get("context").get("glossaryHints").get(0).get("canonical").asString())
                .isEqualTo("платёжное поручение");
    }

    @Test
    void readsARequestWithoutOptionalLists() {
        String json = """
                {"messages": [{"role": "USER", "content": "Привет"}],
                 "context": {"currentDate": "2026-12-01", "language": "ru", "clientName": "ИП Васин"}}
                """;

        AgentStepRequest request = mapper.readValue(json, AgentStepRequest.class);

        assertThat(request.profile()).isNull();
        assertThat(request.tools()).isEmpty();
        assertThat(request.context().glossaryHints()).isEmpty();
        assertThat(request.context().pendingPayment()).isNull();
        assertThat(request.messages()).containsExactly(new LlmMessage(LlmRole.USER, "Привет", List.of(), null));
    }
}
