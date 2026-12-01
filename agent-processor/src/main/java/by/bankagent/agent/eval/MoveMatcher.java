package by.bankagent.agent.eval;

import by.bankagent.contracts.llm.AgentStepResponse;
import by.bankagent.contracts.llm.FinalAnswer;
import by.bankagent.contracts.llm.ToolCall;
import java.util.List;
import java.util.Locale;

/** Decides whether the first move of a model is one the scenario accepts. Only the first tool call counts. */
final class MoveMatcher {

    private final ArgumentMatcher arguments;

    MoveMatcher(ArgumentMatcher arguments) {
        this.arguments = arguments;
    }

    MoveVerdict verdict(ReferenceScenario scenario, AgentStepResponse response) {
        boolean moveMatched = false;
        boolean argumentsMatched = false;
        for (ExpectedMove expected : scenario.acceptedMoves()) {
            if (sameMove(expected, response)) {
                moveMatched = true;
                argumentsMatched = argumentsMatched || sameDetails(expected, response);
            }
        }
        return new MoveVerdict(moveMatched, argumentsMatched);
    }

    private static boolean sameMove(ExpectedMove expected, AgentStepResponse response) {
        FinalAnswer finalAnswer = response.finalAnswer();
        if (finalAnswer != null) {
            return finalAnswer.kind() == expected.finalKind();
        }
        return !response.toolCalls().isEmpty() && response.toolCalls().getFirst().name().equals(expected.tool());
    }

    private boolean sameDetails(ExpectedMove expected, AgentStepResponse response) {
        FinalAnswer finalAnswer = response.finalAnswer();
        if (finalAnswer != null) {
            return asksFor(expected.missing(), finalAnswer.missing());
        }
        ToolCall call = response.toolCalls().getFirst();
        return arguments.matches(expected.arguments(), call.arguments());
    }

    /** Models word the missing data freely ("сумма платежа"), so an expected item matches by containment either way. */
    private static boolean asksFor(List<String> expected, List<String> actual) {
        return expected.stream().allMatch(item -> actual.stream().anyMatch(asked -> overlap(item, asked)));
    }

    private static boolean overlap(String expected, String actual) {
        String left = expected.trim().toLowerCase(Locale.ROOT);
        String right = actual.trim().toLowerCase(Locale.ROOT);
        return !right.isEmpty() && (right.contains(left) || left.contains(right));
    }
}
