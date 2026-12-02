package by.bankagent.facade.chat;

import java.util.List;
import java.util.UUID;

import by.bankagent.contracts.agent.ConversationMessage;
import by.bankagent.contracts.agent.ConversationRole;
import by.bankagent.facade.FacadeProperties;
import by.bankagent.facade.chat.infra.ChatContextCache;
import by.bankagent.facade.chat.infra.ChatStore;
import by.bankagent.facade.chat.infra.MessagePartitions;
import by.bankagent.facade.chat.infra.MessageStore;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Writes messages of a chat and serves its recent context. PostgreSQL is the source of truth;
 * Redis only spares it the read of the context on every turn.
 */
@Service
public class ChatTranscript {

    private final ChatStore chats;
    private final MessageStore messages;
    private final MessagePartitions partitions;
    private final ChatContextCache cache;
    private final TransactionTemplate transaction;
    private final int contextSize;

    public ChatTranscript(
            ChatStore chats, MessageStore messages, MessagePartitions partitions, ChatContextCache cache,
            TransactionTemplate transaction, FacadeProperties properties) {
        this.chats = chats;
        this.messages = messages;
        this.partitions = partitions;
        this.cache = cache;
        this.transaction = transaction;
        this.contextSize = properties.context().size();
    }

    /**
     * Stores the message and makes it the latest one of its chat. The first user message also gives the chat
     * its provisional title.
     */
    public ChatMessage append(ChatMessage message) {
        partitions.ensureFor(message.createdAt());
        transaction.executeWithoutResult(status -> {
            messages.insert(message);
            chats.touch(message.chatId(), message.createdAt());
            if (message.role() == ConversationRole.USER) {
                chats.titleFromFirstMessage(message.chatId(), ChatTitles.fromFirstMessage(message.text()));
            }
        });
        cache.append(message.chatId(), message.toConversationMessage());
        return message;
    }

    /** The latest messages of the chat, oldest first: what the agent receives as history. */
    public List<ConversationMessage> recentContext(UUID chatId) {
        return cache.read(chatId).orElseGet(() -> {
            List<ConversationMessage> stored = messages.latest(chatId, contextSize).stream()
                    .map(ChatMessage::toConversationMessage)
                    .toList();
            cache.put(chatId, stored);
            return stored;
        });
    }
}
