package by.bankagent.contracts.agent;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import by.bankagent.contracts.agent.tool.ToolError;
import by.bankagent.contracts.common.SourceRef;
import org.jspecify.annotations.Nullable;

/**
 * One recorded step of a turn.
 *
 * @param stepId    unique within the chat; facts refer to it
 * @param number    position within the turn, from 1
 * @param tool      tool name for {@link StepType#TOOL_CALL}
 * @param arguments arguments of the tool call as the model gave them
 * @param summary   short description of the result for the user
 * @param error     set when {@code status} is {@link StepStatus#FAILED}
 */
public record TurnStep(
        String stepId,
        int number,
        StepType type,
        @Nullable String tool,
        Map<String, Object> arguments,
        @Nullable String summary,
        List<SourceRef> sources,
        StepStatus status,
        @Nullable ToolError error,
        long durationMs) {

    public TurnStep {
        arguments = Collections.unmodifiableMap(new LinkedHashMap<>(arguments));
        sources = List.copyOf(sources);
    }
}
