package by.bankagent.contracts.agent;

import java.time.Instant;

import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;

/**
 * A message of the chat history the facade keeps.
 *
 * @param turnId turn that produced an agent message; lets the agent find its trace
 */
public record ConversationMessage(
        @NotNull ConversationRole role,
        @NotNull String text,
        @Nullable String turnId,
        @NotNull Instant createdAt) {
}
