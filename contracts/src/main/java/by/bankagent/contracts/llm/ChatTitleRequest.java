package by.bankagent.contracts.llm;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

/**
 * @param userText     first user message of the chat
 * @param agentText    the agent's answer to it; may be empty
 * @param modelProfile model profile to ask; the default profile when null
 */
public record ChatTitleRequest(
        @NotEmpty @Size(max = 2000) String userText,
        @NotNull @Size(max = 4000) String agentText,
        @Nullable String modelProfile) {
}
