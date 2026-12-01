package by.bankagent.contracts.common;

/** Cross-cutting HTTP headers of internal calls (architecture, section 6.3). */
public final class HeaderNames {

    public static final String TRACEPARENT = "traceparent";
    public static final String REQUEST_ID = "X-Request-ID";
    public static final String CLIENT_ID = "X-Client-Id";
    public static final String USER_ID = "X-User-Id";
    public static final String CHAT_ID = "X-Chat-Id";
    public static final String TURN_ID = "X-Turn-Id";
    public static final String ACCEPT_LANGUAGE = "Accept-Language";
    /** Caller-chosen key of a write operation; {@code bank-adapter} derives the bank's UUID key from it. */
    public static final String IDEMPOTENCY_KEY = "X-Idempotency-Key";

    private HeaderNames() {
    }
}
