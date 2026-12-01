package by.bankagent.agent.trace;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * @param userText the user's message; null for a dialog event
 */
public record TurnStart(
        String turnId,
        String chatId,
        long clientId,
        TurnKind kind,
        @Nullable String userText,
        @Nullable String modelProfile,
        Instant createdAt) {
}
