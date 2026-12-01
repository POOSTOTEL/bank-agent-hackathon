package by.bankagent.contracts.llm;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

/**
 * The model's next step: either tool calls or the final answer, never both.
 *
 * @param toolCalls   empty when the step is final
 * @param finalAnswer JSON member {@code final}; null when the model asked for tools
 * @param rawResponse the provider's response as received, stored for incident analysis
 */
public record AgentStepResponse(
        List<ToolCall> toolCalls,
        @JsonProperty("final") @Nullable FinalAnswer finalAnswer,
        LlmUsage usage,
        @Nullable String rawResponse) {

    public AgentStepResponse {
        toolCalls = toolCalls == null ? List.of() : List.copyOf(toolCalls);
    }
}
