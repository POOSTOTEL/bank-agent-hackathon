package by.bankagent.facade.chat;

import java.time.Instant;
import java.util.UUID;

import by.bankagent.contracts.agent.ConversationMessage;
import by.bankagent.contracts.agent.ConversationRole;
import by.bankagent.contracts.agent.TurnStatus;
import by.bankagent.contracts.audit.MessageChannel;
import org.jspecify.annotations.Nullable;

/**
 * One message of a chat as the facade stores it.
 *
 * @param channel      how a user message was entered; null for the other roles
 * @param status       outcome of the turn or event behind an agent message; null for a user message
 * @param turnId       agent turn that produced the message
 * @param modelProfile model profile the turn ran on
 */
public record ChatMessage(
        UUID messageId,
        UUID chatId,
        ConversationRole role,
        @Nullable MessageChannel channel,
        String text,
        @Nullable TurnStatus status,
        MessageDetails details,
        @Nullable String turnId,
        @Nullable String modelProfile,
        Instant createdAt) {

    public static ChatMessage fromUser(UUID chatId, String text, MessageChannel channel, Instant createdAt) {
        return new ChatMessage(UUID.randomUUID(), chatId, ConversationRole.USER, channel, text, null,
                MessageDetails.NONE, null, null, createdAt);
    }

    /** The message in the form the agent receives as history. */
    public ConversationMessage toConversationMessage() {
        return new ConversationMessage(role, text, turnId, createdAt);
    }
}
