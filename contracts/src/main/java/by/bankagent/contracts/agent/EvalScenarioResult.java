package by.bankagent.contracts.agent;

import by.bankagent.contracts.llm.FinalKind;
import org.jspecify.annotations.Nullable;

/**
 * The first step of one model on one reference scenario.
 *
 * @param expectedTool      tool the scenario expects first; null when it expects a final message
 * @param expectedFinalKind kind of the final message the scenario expects first; null when it expects a tool
 * @param actualTool        first tool the model called; null when it answered without a tool or failed
 * @param actualFinalKind   kind of the model's final message; null when it called a tool or failed
 * @param toolMatched       the model made the expected first move
 * @param argumentsMatched  the arguments the scenario lists equal the model's; false when {@code toolMatched} is false
 * @param errorCode         set when the step failed, for example {@code LLM_INVALID_OUTPUT}
 */
public record EvalScenarioResult(
        String scenarioId,
        String utterance,
        @Nullable String expectedTool,
        @Nullable FinalKind expectedFinalKind,
        @Nullable String actualTool,
        @Nullable FinalKind actualFinalKind,
        boolean toolMatched,
        boolean argumentsMatched,
        long latencyMs,
        @Nullable String errorCode) {
}
