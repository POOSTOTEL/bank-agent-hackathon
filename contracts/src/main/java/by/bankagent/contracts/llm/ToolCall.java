package by.bankagent.contracts.llm;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;

/**
 * @param id        identifier of the call; the tool result and the facts of the final answer refer to it
 * @param name      tool name, for example {@code find_payments}
 * @param arguments JSON object as produced by the model, null values included; null is read as empty
 */
public record ToolCall(@NotBlank String id, @NotBlank String name, Map<String, Object> arguments) {

    public ToolCall {
        arguments = arguments == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(arguments));
    }
}
