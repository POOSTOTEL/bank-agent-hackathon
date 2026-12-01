package by.bankagent.agent.eval;

import static org.assertj.core.api.Assertions.assertThat;

import by.bankagent.contracts.llm.AgentStepResponse;
import by.bankagent.contracts.llm.FinalAnswer;
import by.bankagent.contracts.llm.FinalKind;
import by.bankagent.contracts.llm.LlmUsage;
import by.bankagent.contracts.llm.ToolCall;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MoveMatcherTest {

    private static final LlmUsage USAGE = new LlmUsage("stub", "stub-model", "agent_system_v1", 10, 5, 100);
    private static final MoveMatcher MATCHER =
            new MoveMatcher(new ArgumentMatcher(new RelativeDates(LocalDate.parse("2026-12-01"))));

    private static final ExpectedMove FIND_PAYMENTS = new ExpectedMove(
            "find_payments", Map.of("counterparty", Map.of("contains", "ал"), "dateFrom", "${today-30d}"), null, List.of());
    private static final ExpectedMove ASK_RECIPIENT =
            new ExpectedMove(null, Map.of(), FinalKind.CLARIFICATION, List.of("получатель"));

    @Test
    void sameToolWithListedArgumentsMatchesBoth() {
        MoveVerdict verdict = MATCHER.verdict(scenario(FIND_PAYMENTS),
                calls(new ToolCall("c1", "find_payments", Map.of("counterparty", "Алфа", "dateFrom", "2026-11-01"))));

        assertThat(verdict).isEqualTo(new MoveVerdict(true, true));
    }

    @Test
    void sameToolWithOtherDateMatchesOnlyTheMove() {
        MoveVerdict verdict = MATCHER.verdict(scenario(FIND_PAYMENTS),
                calls(new ToolCall("c1", "find_payments", Map.of("counterparty", "Алфа", "dateFrom", "2026-11-02"))));

        assertThat(verdict).isEqualTo(new MoveVerdict(true, false));
    }

    @Test
    void otherToolMatchesNothing() {
        MoveVerdict verdict = MATCHER.verdict(scenario(FIND_PAYMENTS),
                calls(new ToolCall("c1", "get_balances", Map.of())));

        assertThat(verdict).isEqualTo(new MoveVerdict(false, false));
    }

    @Test
    void onlyTheFirstToolCallCounts() {
        MoveVerdict verdict = MATCHER.verdict(scenario(FIND_PAYMENTS), calls(
                new ToolCall("c1", "get_balances", Map.of()),
                new ToolCall("c2", "find_payments", Map.of("counterparty", "Алфа", "dateFrom", "2026-11-01"))));

        assertThat(verdict.moveMatched()).isFalse();
    }

    @Test
    void alternativeMoveCountsAsCorrect() {
        MoveVerdict verdict = MATCHER.verdict(scenario(FIND_PAYMENTS, ASK_RECIPIENT),
                answer(FinalKind.CLARIFICATION, "Получатель платежа"));

        assertThat(verdict).isEqualTo(new MoveVerdict(true, true));
    }

    @Test
    void clarificationThatDoesNotAskForTheMissingDataMatchesOnlyTheMove() {
        MoveVerdict verdict = MATCHER.verdict(scenario(ASK_RECIPIENT), answer(FinalKind.CLARIFICATION, "сумма"));

        assertThat(verdict).isEqualTo(new MoveVerdict(true, false));
    }

    @Test
    void answerInsteadOfClarificationMatchesNothing() {
        MoveVerdict verdict = MATCHER.verdict(scenario(ASK_RECIPIENT), answer(FinalKind.ANSWER, "получатель"));

        assertThat(verdict).isEqualTo(new MoveVerdict(false, false));
    }

    @Test
    void amountsCompareAsNumbersAndTextIgnoresCase() {
        ArgumentMatcher arguments = new ArgumentMatcher(new RelativeDates(LocalDate.parse("2026-12-01")));

        assertThat(arguments.matches(Map.of("amount", "500"), Map.of("amount", "500.00"))).isTrue();
        assertThat(arguments.matches(Map.of("amount", "500"), Map.of("amount", "500.01"))).isFalse();
        assertThat(arguments.matches("ООО Альфа", " ооо альфа ")).isTrue();
        assertThat(arguments.matches(Map.of("anyOf", List.of("a", "b")), "B")).isTrue();
        assertThat(arguments.matches(Map.of("anyOf", List.of("a", "b")), "c")).isFalse();
        assertThat(arguments.matches(List.of("a", "b"), List.of("a"))).isFalse();
        assertThat(arguments.matches(Map.of("amount", "500"), Map.of())).isFalse();
    }

    private static ReferenceScenario scenario(ExpectedMove... moves) {
        return new ReferenceScenario("s", 2000000020L, "utterance", List.of(), false, List.of(moves));
    }

    private static AgentStepResponse calls(ToolCall... calls) {
        return new AgentStepResponse(List.of(calls), null, USAGE, "raw");
    }

    private static AgentStepResponse answer(FinalKind kind, String missing) {
        return new AgentStepResponse(List.of(),
                new FinalAnswer(kind, "text", List.of(), List.of(), List.of(), List.of(missing), null), USAGE, "raw");
    }
}
