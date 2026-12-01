package by.bankagent.contracts.llm;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;

/**
 * One message of the conversation sent to the model. The system prompt is not part of it: {@code llm-service} adds it.
 *
 * @param content    text of a user, assistant or event message; JSON of the tool result for {@link LlmRole#TOOL}
 * @param toolCalls  calls requested by the model in an {@link LlmRole#ASSISTANT} message; null is read as empty
 * @param toolCallId for {@link LlmRole#TOOL}: the call this message answers
 */
public record LlmMessage(
        @NotNull LlmRole role,
        @Nullable String content,
        List<@Valid ToolCall> toolCalls,
        @Nullable String toolCallId) {

    public LlmMessage {
        toolCalls = toolCalls == null ? List.of() : List.copyOf(toolCalls);
    }
}
