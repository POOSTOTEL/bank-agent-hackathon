package by.bankagent.facade.chat;

import java.time.Instant;
import java.util.UUID;

/**
 * A conversation of one client with the agent.
 *
 * @param updatedAt time of the latest message, or of creation while the chat is empty
 */
public record Chat(UUID chatId, long clientId, String title, TitleSource titleSource, Instant createdAt, Instant updatedAt) {
}
