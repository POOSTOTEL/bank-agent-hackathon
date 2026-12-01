package by.bankagent.contracts.llm;

import java.util.Map;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * @param description what the tool does and when to call it, written for the model
 * @param parameters  JSON Schema of the arguments, built from the tool's parameter record
 */
public record ToolDefinition(@NotBlank String name, @NotBlank String description, @NotNull Map<String, Object> parameters) {
}
