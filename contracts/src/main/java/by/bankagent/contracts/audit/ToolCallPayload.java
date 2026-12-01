package by.bankagent.contracts.audit;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import by.bankagent.contracts.agent.StepStatus;
import by.bankagent.contracts.common.SourceRef;
import org.jspecify.annotations.Nullable;

/**
 * Payload of {@code TOOL_CALL}, published by {@code agent-processor}.
 *
 * @param stepId    step of the turn's trace
 * @param arguments arguments as the model gave them
 * @param summary   short description of the result
 * @param errorCode set when {@code status} is {@link StepStatus#FAILED}
 */
public record ToolCallPayload(
        String stepId,
        String tool,
        Map<String, Object> arguments,
        StepStatus status,
        @Nullable String summary,
        List<SourceRef> sources,
        @Nullable String errorCode,
        long durationMs) implements AuditPayload {

    public ToolCallPayload {
        arguments = Collections.unmodifiableMap(new LinkedHashMap<>(arguments));
        sources = List.copyOf(sources);
    }
}
