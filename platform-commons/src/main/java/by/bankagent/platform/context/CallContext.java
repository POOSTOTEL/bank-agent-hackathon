package by.bankagent.platform.context;

import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;
import org.slf4j.MDC;

/**
 * Identifiers of the request being processed: who it is made for and which dialog it belongs to.
 * They live in the MDC of the current thread, so they appear in every log record, are sent with every
 * outgoing internal call and are written to every audit event. The inbound filter fills them from the
 * cross-cutting headers; a service binds the ones it creates itself (the facade - client and chat,
 * the agent - turn).
 */
public final class CallContext {

    public static final String REQUEST_ID = "requestId";
    public static final String CLIENT_ID = "clientId";
    public static final String USER_ID = "userId";
    public static final String CHAT_ID = "chatId";
    public static final String TURN_ID = "turnId";

    private static final Pattern NUMERIC_ID = Pattern.compile("\\d{1,18}");
    private static final Pattern DIALOG_ID = Pattern.compile("[A-Za-z0-9._:-]{1,64}");

    private CallContext() {
    }

    public static Optional<String> requestId() {
        return Optional.ofNullable(MDC.get(REQUEST_ID));
    }

    public static Optional<Long> clientId() {
        return Optional.ofNullable(MDC.get(CLIENT_ID)).map(Long::valueOf);
    }

    public static Optional<Long> userId() {
        return Optional.ofNullable(MDC.get(USER_ID)).map(Long::valueOf);
    }

    public static Optional<String> chatId() {
        return Optional.ofNullable(MDC.get(CHAT_ID));
    }

    public static Optional<String> turnId() {
        return Optional.ofNullable(MDC.get(TURN_ID));
    }

    public static void bindClient(long clientId, long userId) {
        MDC.put(CLIENT_ID, Long.toString(clientId));
        MDC.put(USER_ID, Long.toString(userId));
    }

    public static void bindChat(String chatId) {
        MDC.put(CHAT_ID, requireDialogId(chatId));
    }

    public static void bindTurn(String turnId) {
        MDC.put(TURN_ID, requireDialogId(turnId));
    }

    /** Removes every identifier from the current thread. */
    public static void clear() {
        MDC.remove(REQUEST_ID);
        MDC.remove(CLIENT_ID);
        MDC.remove(USER_ID);
        MDC.remove(CHAT_ID);
        MDC.remove(TURN_ID);
    }

    /**
     * Fills the context from header values received from outside. A value of an unexpected shape is
     * ignored rather than trusted: these values end up in logs and outgoing headers.
     */
    static void bindInbound(
            @Nullable String requestId,
            @Nullable String clientId,
            @Nullable String userId,
            @Nullable String chatId,
            @Nullable String turnId) {
        MDC.put(REQUEST_ID, isUuid(requestId) ? requestId : UUID.randomUUID().toString());
        putIfMatches(CLIENT_ID, clientId, NUMERIC_ID);
        putIfMatches(USER_ID, userId, NUMERIC_ID);
        putIfMatches(CHAT_ID, chatId, DIALOG_ID);
        putIfMatches(TURN_ID, turnId, DIALOG_ID);
    }

    private static void putIfMatches(String key, @Nullable String value, Pattern shape) {
        if (value != null && shape.matcher(value).matches()) {
            MDC.put(key, value);
        }
    }

    private static boolean isUuid(@Nullable String value) {
        if (value == null) {
            return false;
        }
        try {
            return UUID.fromString(value).toString().equalsIgnoreCase(value);
        } catch (IllegalArgumentException notUuid) {
            return false;
        }
    }

    private static String requireDialogId(String value) {
        if (!DIALOG_ID.matcher(value).matches()) {
            throw new IllegalArgumentException("Identifier must match " + DIALOG_ID.pattern() + ": " + value);
        }
        return value;
    }
}
