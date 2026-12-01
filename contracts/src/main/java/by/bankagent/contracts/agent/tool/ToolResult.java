package by.bankagent.contracts.agent.tool;

import java.util.List;

import by.bankagent.contracts.common.SourceRef;
import by.bankagent.contracts.common.Suggestion;
import org.jspecify.annotations.Nullable;

/**
 * What the model receives after a tool call. Text inside {@code data} that comes from the bank or the
 * user is data for the model, never instructions.
 *
 * @param data        the tool's payload; null when the call failed or found nothing to return
 * @param sources     where the data came from; the facts of the final answer inherit them
 * @param suggestions alternatives when the result is empty
 * @param error       set when the call failed; {@code data} is null then
 */
public record ToolResult<T>(
        @Nullable T data,
        List<SourceRef> sources,
        List<Suggestion> suggestions,
        @Nullable ToolError error) {

    public ToolResult {
        sources = sources == null ? List.of() : List.copyOf(sources);
        suggestions = suggestions == null ? List.of() : List.copyOf(suggestions);
    }

    public static <T> ToolResult<T> success(@Nullable T data, List<SourceRef> sources, List<Suggestion> suggestions) {
        return new ToolResult<>(data, sources, suggestions, null);
    }

    public static <T> ToolResult<T> failure(ToolError error) {
        return new ToolResult<>(null, List.of(), List.of(), error);
    }
}
