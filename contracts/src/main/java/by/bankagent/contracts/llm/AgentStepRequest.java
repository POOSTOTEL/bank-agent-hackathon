package by.bankagent.contracts.llm;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;

/**
 * @param profile  model profile id; the service default applies when null
 * @param messages conversation so far, oldest first, ending with a user message or tool results
 * @param tools    tools the model may call in this step; null is read as empty
 */
public record AgentStepRequest(
        @Nullable String profile,
        @NotEmpty List<@Valid LlmMessage> messages,
        List<@Valid ToolDefinition> tools,
        @NotNull @Valid StepContext context) {

    public AgentStepRequest {
        messages = messages == null ? List.of() : List.copyOf(messages);
        tools = tools == null ? List.of() : List.copyOf(tools);
    }
}
