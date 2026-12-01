package by.bankagent.contracts.audit;

/** Paths, query parameters and the Kafka topic of {@code audit-service}. */
public final class AuditServiceApi {

    /** Topic the Java services publish {@link AuditEvent} to; the key is the chat id, else the client id. */
    public static final String TOPIC = "audit.events.v1";
    /** Dead-letter topic for records that could not be parsed. */
    public static final String DEAD_LETTER_TOPIC = TOPIC + ".dlt";

    public static final String BASE_PATH = "/internal/v1";

    /** GET with the filters below: {@link AuditEventPage}, newest first. */
    public static final String EVENTS = BASE_PATH + "/events";
    /** GET: {@link AuditEvent}. */
    public static final String EVENT = EVENTS + "/{eventId}";

    public static final String PARAM_CLIENT_ID = "clientId";
    public static final String PARAM_CHAT_ID = "chatId";
    public static final String PARAM_TURN_ID = "turnId";
    /** An {@link AuditEventType} name. */
    public static final String PARAM_TYPE = "type";
    /** ISO-8601 instant, inclusive lower bound of {@code occurredAt}. */
    public static final String PARAM_FROM = "from";
    /** ISO-8601 instant, exclusive upper bound of {@code occurredAt}. */
    public static final String PARAM_TO = "to";
    public static final String PARAM_TRACE_ID = "traceId";
    /** {@link AuditEventPage#nextCursor()} of the previous page. */
    public static final String PARAM_CURSOR = "cursor";
    public static final String PARAM_LIMIT = "limit";

    public static final int MAX_LIMIT = 200;

    private AuditServiceApi() {
    }
}
