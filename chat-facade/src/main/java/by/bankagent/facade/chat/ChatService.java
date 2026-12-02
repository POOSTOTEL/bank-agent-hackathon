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
import by.bankagent.facade.chat.infra.LlmTitleClient;
import by.bankagent.facade.chat.infra.MessageStore;
import by.bankagent.platform.context.CallContextTaskDecorator;
import by.bankagent.platform.error.ApiException;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Chats of a client and their history. Every read checks that the chat belongs to the client. */
@Service
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);

    private static final int LISTED_CHATS_LIMIT = 100;
    private static final String DEFAULT_TITLE_KEY = "chat.default-title";
    private static final String CURSOR_PARAMETER = "before";
    private static final String CURSOR_INVALID_KEY = "chat.cursor-invalid";

    private final ChatStore chats;
    private final MessageStore messages;
    private final FacadeTexts texts;
    private final LlmTitleClient titleClient;
    private final Clock clock;
    private final Counter titleFailures;
    private final CallContextTaskDecorator callContext = new CallContextTaskDecorator();

    public ChatService(
            ChatStore chats, MessageStore messages, FacadeTexts texts, LlmTitleClient titleClient, Clock clock,
            MeterRegistry meters) {
        this.chats = chats;
        this.messages = messages;
        this.texts = texts;
        this.titleClient = titleClient;
        this.clock = clock;
        this.titleFailures = Counter.builder("chat.title.failures")
                .description("Chat titles the model did not provide").register(meters);
    }

    /**
     * @param title title chosen by the user; a default one is given when it is null or blank
     */
    public Chat create(long clientId, @Nullable String title) {
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        boolean chosenByUser = title != null && !title.isBlank();
        String chosenTitle = chosenByUser ? title.strip() : texts.text(DEFAULT_TITLE_KEY);
        TitleSource source = chosenByUser ? TitleSource.USER : TitleSource.DEFAULT;
        Chat chat = new Chat(UUID.randomUUID(), clientId, chosenTitle, source, now, now);
        chats.insert(chat);
        return chat;
    }

    /**
     * Asks the model, in the background, to summarize the first message of the chat and the agent's answer. It is
     * asked once per chat: the first caller wins, later ones and chats titled by the user do nothing. A failure
     * leaves the title as it is.
     */
    public void requestModelTitle(UUID chatId, String agentText, @Nullable String modelProfile) {
        if (!chats.claimModelTitle(chatId)) {
            return;
        }
        Thread.ofVirtual().start(callContext.decorate(() -> {
            try {
                String firstMessage = messages.firstUserText(chatId).orElseThrow();
                chats.titleFromModel(chatId, titleClient.title(firstMessage, agentText, modelProfile));
            } catch (RuntimeException failure) {
                titleFailures.increment();
                log.warn("Title was not obtained, the first message stays the title: {}", failure.toString());
            }
        }));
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
