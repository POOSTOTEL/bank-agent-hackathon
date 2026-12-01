package by.bankagent.contracts.audit;

import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * Payload of {@code LLM_CALL}, published by {@code agent-processor}. The prompt and the model's answer
 * are not copied here: they are stored in the agent's {@code llm_call} table.
 *
 * @param profile        requested model profile
 * @param model          model name at the provider; null when the call failed before an answer
 * @param promptVersion  version of the system prompt; null when the call failed before an answer
 * @param requestedTools names of the tools the model asked to call
 * @param errorCode      set when {@code outcome} is {@link LlmCallOutcome#ERROR}
 */
public record LlmCallPayload(
        String profile,
        @Nullable String model,
        @Nullable String promptVersion,
        int promptTokens,
        int completionTokens,
        long latencyMs,
        LlmCallOutcome outcome,
        List<String> requestedTools,
        @Nullable String errorCode) implements AuditPayload {

    public LlmCallPayload {
        requestedTools = List.copyOf(requestedTools);
    }
}
