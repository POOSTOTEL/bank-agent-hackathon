package by.bankagent.agent.turn;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import by.bankagent.agent.support.Fakes;
import by.bankagent.agent.support.IntegrationTest;
import by.bankagent.agent.support.LlmScript;
import by.bankagent.agent.support.TestData;
import by.bankagent.contracts.agent.AgentReply;
import by.bankagent.contracts.agent.StepStatus;
import by.bankagent.contracts.agent.StepType;
import by.bankagent.contracts.agent.TurnStatus;
import by.bankagent.contracts.agent.TurnStep;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/**
 * A call that has already started is cut at the deadline of the turn. The test clock stands still, so
 * the whole limit of two seconds is spent waiting for the slow neighbour in real time.
 */
@TestPropertySource(properties = "agent.turn-timeout=2s")
class TurnDeadlineTest extends IntegrationTest {

    private static final Duration SLOW_RESPONSE = Duration.ofSeconds(10);
    private static final Duration LIMIT_WITH_MARGIN = Duration.ofSeconds(5);

    @Test
    void slowModelCallIsCutAtTheDeadlineOfTheTurn() throws Exception {
        llmScript().thenCallsAfter(SLOW_RESPONSE, LlmScript.call("call-1", "get_balances", Map.of()));

        long startedAt = System.nanoTime();
        AgentReply reply = turn("Какой у меня баланс?");
        Duration took = Duration.ofNanos(System.nanoTime() - startedAt);

        assertThat(took).isLessThan(LIMIT_WITH_MARGIN);
        assertThat(reply.status()).isEqualTo(TurnStatus.INCOMPLETE);
        assertThat(reply.errorCode()).isNull();
        TurnStep last = reply.steps().getLast();
        assertThat(last.type()).isEqualTo(StepType.FINAL_ANSWER);
        assertThat(last.error().code()).isEqualTo("TIME_LIMIT_REACHED");
        assertThat(reply.text()).startsWith("Я не довёл запрос до конца: истекло время, отведённое на один запрос (2 с).");
        assertThat(jdbc.sql("select status from agent_turn where turn_id = :turnId")
                .param("turnId", reply.turnId()).query(String.class).single()).isEqualTo("INCOMPLETE");
    }

    @Test
    void slowToolCallIsCutAtTheDeadlineAndToldAsUnfinished() throws Exception {
        NEIGHBOURS.stubFor(get(urlPathEqualTo(Fakes.BALANCES)).willReturn(
                okJson(json.writeValueAsString(TestData.balances())).withFixedDelay((int) SLOW_RESPONSE.toMillis())));
        LlmScript llm = llmScript().thenCalls(LlmScript.call("call-1", "get_balances", Map.of()));

        long startedAt = System.nanoTime();
        AgentReply reply = turn("Какой у меня баланс?");
        Duration took = Duration.ofNanos(System.nanoTime() - startedAt);

        assertThat(took).isLessThan(LIMIT_WITH_MARGIN);
        assertThat(reply.status()).isEqualTo(TurnStatus.INCOMPLETE);
        assertThat(reply.steps()).extracting(TurnStep::type)
                .containsExactly(StepType.TEXT_NORMALIZATION, StepType.TOOL_CALL, StepType.FINAL_ANSWER);
        TurnStep cut = reply.steps().get(1);
        assertThat(cut.tool()).isEqualTo("get_balances");
        assertThat(cut.status()).isEqualTo(StepStatus.FAILED);
        assertThat(cut.error().code()).isEqualTo("TIME_LIMIT_REACHED");
        assertThat(cut.summary()).isEqualTo("Ответ не получен за отведённое время, результат вызова неизвестен");
        assertThat(reply.facts()).isEmpty();
        assertThat(reply.text()).contains("Не удалось: Ответ не получен за отведённое время");
        assertThat(llm.requests()).hasSize(1);
    }
}
