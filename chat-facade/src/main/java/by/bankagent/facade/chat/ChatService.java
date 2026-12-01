package by.bankagent.facade.chat;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.contracts.common.FieldViolation;
import by.bankagent.contracts.common.ProblemProperties;
import by.bankagent.facade.FacadeTexts;
import by.bankagent.facade.chat.infra.ChatStore;
import by.bankagent.facade.chat.infra.MessageStore;
import by.bankagent.platform.error.ApiException;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

/** Chats of a client and their history. Every read checks that the chat belongs to the client. */
@Service
public class ChatService {

    private static final int LISTED_CHATS_LIMIT = 100;
    private static final String DEFAULT_TITLE_KEY = "chat.default-title";
    private static final String CURSOR_PARAMETER = "before";
    private static final String CURSOR_INVALID_KEY = "chat.cursor-invalid";

    private final ChatStore chats;
    private final MessageStore messages;
    private final FacadeTexts texts;
    private final Clock clock;

    public ChatService(ChatStore chats, MessageStore messages, FacadeTexts texts, Clock clock) {
        this.chats = chats;
        this.messages = messages;
        this.texts = texts;
        this.clock = clock;
    }

    /**
     * @param title title chosen by the user; a default one is given when it is null or blank
     */
    public Chat create(long clientId, @Nullable String title) {
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        String chosenTitle = title == null || title.isBlank() ? texts.text(DEFAULT_TITLE_KEY) : title.strip();
        Chat chat = new Chat(UUID.randomUUID(), clientId, chosenTitle, now, now);
        chats.insert(chat);
        return chat;
    }

    /** The most recently updated chats of the client. */
    public List<Chat> list(long clientId) {
        return chats.latest(clientId, LISTED_CHATS_LIMIT);
    }

    /**
     * The chat of the client. A chat of another client is reported exactly as a missing one, so that
     * identifiers cannot be probed.
     */
    public Chat require(long clientId, String chatId) {
        return find(clientId, chatId).orElseThrow(() -> new ApiException(CommonErrorCode.NOT_FOUND));
    }

    /** The chat, if it exists and belongs to the client. */
    public Optional<Chat> find(long clientId, String chatId) {
        return parse(chatId).flatMap(id -> chats.find(id, clientId));
    }

    /**
     * @param before cursor of the previous page as received from the UI; the latest messages without it
     */
    public MessagePage history(long clientId, String chatId, @Nullable String before, int limit) {
        Chat chat = require(clientId, chatId);
        MessageCursor cursor = before == null ? null : MessageCursor.decode(before).orElseThrow(this::invalidCursor);
        return messages.page(chat.chatId(), cursor, limit);
    }

    private ApiException invalidCursor() {
        FieldViolation violation = new FieldViolation(CURSOR_PARAMETER, texts.text(CURSOR_INVALID_KEY));
        return new ApiException(CommonErrorCode.VALIDATION_FAILED)
                .withProperty(ProblemProperties.VIOLATIONS, List.of(violation));
    }

    private static Optional<UUID> parse(String chatId) {
        try {
            return Optional.of(UUID.fromString(chatId));
        } catch (IllegalArgumentException notUuid) {
            return Optional.empty();
        }
    }
}
