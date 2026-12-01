package by.bankagent.agent.trace;

import by.bankagent.contracts.agent.TurnStep;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A step as stored in the trace.
 *
 * @param toolCallId id the model gave to the tool call; facts of the same turn refer to it
 * @param references objects the step found
 */
public record RecordedStep(TurnStep step, @Nullable String toolCallId, List<FoundReference> references) {

    public RecordedStep {
        references = List.copyOf(references);
    }
}
