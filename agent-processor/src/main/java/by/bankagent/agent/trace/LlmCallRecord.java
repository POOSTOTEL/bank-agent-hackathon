package by.bankagent.agent.trace;

import by.bankagent.contracts.audit.LlmCallOutcome;
import by.bankagent.contracts.llm.AgentStepRequest;
import by.bankagent.contracts.llm.AgentStepResponse;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * One call of the model with its full request and response, kept for incident analysis.
 *
 * @param profile  profile that served the call, else the requested one
 * @param response null when the call failed
 */
public record LlmCallRecord(
        String turnId,
        String chatId,
        int stepNumber,
        String profile,
        @Nullable String model,
        @Nullable String promptVersion,
        AgentStepRequest request,
        @Nullable AgentStepResponse response,
        int promptTokens,
        int completionTokens,
        long latencyMs,
        LlmCallOutcome outcome,
        @Nullable String errorCode,
        Instant createdAt) {
}
