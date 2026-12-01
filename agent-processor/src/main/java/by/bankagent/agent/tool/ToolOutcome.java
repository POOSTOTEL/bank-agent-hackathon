package by.bankagent.agent.tool;

import by.bankagent.agent.trace.FoundReference;
import by.bankagent.contracts.agent.tool.ToolError;
import by.bankagent.contracts.agent.tool.ToolResult;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A finished tool call.
 *
 * @param result       what the model receives
 * @param summary      short description of the result for the trace and the user
 * @param references   objects of the bank the call found
 * @param intentEffect set when the call touched the payment intent of the chat
 */
public record ToolOutcome(
        ToolResult<?> result, String summary, List<FoundReference> references, @Nullable IntentEffect intentEffect) {

    public ToolOutcome {
        references = List.copyOf(references);
    }

    static ToolOutcome of(ToolResult<?> result, String summary) {
        return new ToolOutcome(result, summary, List.of(), null);
    }

    static ToolOutcome failed(ToolError error) {
        return of(ToolResult.failure(error), error.message());
    }

    ToolOutcome withReferences(List<FoundReference> found) {
        return new ToolOutcome(result, summary, found, intentEffect);
    }

    ToolOutcome withIntentEffect(IntentEffect effect) {
        return new ToolOutcome(result, summary, references, effect);
    }

    public boolean succeeded() {
        return result.error() == null;
    }
}
