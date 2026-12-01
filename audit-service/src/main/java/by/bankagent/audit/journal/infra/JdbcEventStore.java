package by.bankagent.audit.journal.infra;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import by.bankagent.audit.journal.EventCursor;
import by.bankagent.audit.journal.EventQuery;
import by.bankagent.audit.journal.EventStore;
import by.bankagent.contracts.audit.AuditEvent;
import by.bankagent.contracts.audit.AuditEventType;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

@Repository
class JdbcEventStore implements EventStore {

    private static final Logger log = LoggerFactory.getLogger(JdbcEventStore.class);

    /**
     * The whole batch travels as one JSON array of events in the form of the contract, so a batch is
     * one statement and one round trip whatever its size.
     */
    private static final String INSERT = """
            INSERT INTO audit_event
                (event_id, occurred_at, service, type, client_id, user_id, chat_id, turn_id, trace_id, payload)
            SELECT "eventId", "occurredAt", service, type, "clientId", "userId", "chatId", "turnId", "traceId", payload
            FROM jsonb_to_recordset(CAST(:events AS jsonb)) AS event(
                "eventId" text, "occurredAt" timestamptz, service text, type text, "clientId" bigint,
                "userId" bigint, "chatId" text, "turnId" text, "traceId" text, payload jsonb)
            ON CONFLICT (occurred_at, event_id) DO NOTHING
            """;

    private static final String SELECT = """
            SELECT event_id, occurred_at, service, type, client_id, user_id, chat_id, turn_id, trace_id,
                   CAST(payload AS text) AS payload
            FROM audit_event
            """;

    private static final String NEWEST_FIRST = " ORDER BY occurred_at DESC, event_id DESC LIMIT :limit";

    private final JdbcClient jdbc;
    private final JsonMapper jsonMapper;

    JdbcEventStore(JdbcClient jdbc, JsonMapper jsonMapper) {
        this.jdbc = jdbc;
        this.jsonMapper = jsonMapper;
    }

    @Override
    public InsertResult insert(List<AuditEvent> events) {
        try {
            return new InsertResult(insertBatch(events), List.of());
        } catch (DataIntegrityViolationException refusedContent) {
            log.warn("The database refused a batch of {} audit events with SQL state {}, storing them one by one",
                    events.size(), sqlState(refusedContent));
            return insertOneByOne(events);
        }
    }

    @Override
    public List<AuditEvent> find(EventQuery query, int limit) {
        Map<String, Object> parameters = new LinkedHashMap<>();
        List<String> conditions = new ArrayList<>();
        addEquality(conditions, parameters, "client_id", query.clientId());
        addEquality(conditions, parameters, "chat_id", query.chatId());
        addEquality(conditions, parameters, "turn_id", query.turnId());
        addEquality(conditions, parameters, "type", query.type() == null ? null : query.type().name());
        addEquality(conditions, parameters, "trace_id", query.traceId());
        if (query.from() != null) {
            conditions.add("occurred_at >= :from");
            parameters.put("from", toColumnValue(query.from()));
        }
        if (query.to() != null) {
            conditions.add("occurred_at < :to");
            parameters.put("to", toColumnValue(query.to()));
        }
        EventCursor cursor = query.cursor();
        if (cursor != null) {
            conditions.add("(occurred_at, event_id) < (:cursorOccurredAt, :cursorEventId)");
            parameters.put("cursorOccurredAt", toColumnValue(cursor.occurredAt()));
            parameters.put("cursorEventId", cursor.eventId());
        }
        parameters.put("limit", limit);
        String where = conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);
        return jdbc.sql(SELECT + where + NEWEST_FIRST).params(parameters).query(this::toEvent).list();
    }

    @Override
    public Optional<AuditEvent> findById(String eventId) {
        return jdbc.sql(SELECT + " WHERE event_id = :eventId ORDER BY occurred_at LIMIT 1")
                .param("eventId", eventId)
                .query(this::toEvent)
                .optional();
    }

    private int insertBatch(List<AuditEvent> events) {
        List<AuditEvent> rows = events.stream().map(JdbcEventStore::withColumnPrecision).toList();
        return jdbc.sql(INSERT).param("events", jsonMapper.writeValueAsString(rows)).update();
    }

    /** Finds the events the database refuses, so that the rest of the batch is not lost with them. */
    private InsertResult insertOneByOne(List<AuditEvent> events) {
        int inserted = 0;
        List<AuditEvent> notStorable = new ArrayList<>();
        for (AuditEvent event : events) {
            try {
                inserted += insertBatch(List.of(event));
            } catch (DataIntegrityViolationException refusedContent) {
                log.warn("Audit event {} of type {} cannot be stored, SQL state {}",
                        event.eventId(), event.type(), sqlState(refusedContent));
                notStorable.add(event);
            }
        }
        return new InsertResult(inserted, notStorable);
    }

    /**
     * {@code timestamptz} keeps microseconds and would round a finer value, possibly into the next
     * month, for which no partition was prepared. Cutting the value here keeps it in its month.
     */
    private static AuditEvent withColumnPrecision(AuditEvent event) {
        return new AuditEvent(
                event.eventId(), event.occurredAt().truncatedTo(ChronoUnit.MICROS), event.service(), event.type(),
                event.clientId(), event.userId(), event.chatId(), event.turnId(), event.traceId(), event.payload());
    }

    /** The message of the database quotes the refused content, so only the state goes to the log. */
    private static String sqlState(DataIntegrityViolationException refusedContent) {
        return refusedContent.getMostSpecificCause() instanceof SQLException cause ? cause.getSQLState() : "unknown";
    }

    private static void addEquality(
            List<String> conditions, Map<String, Object> parameters, String column, @Nullable Object value) {
        if (value != null) {
            conditions.add(column + " = :" + column);
            parameters.put(column, value);
        }
    }

    /** The PostgreSQL driver has no mapping for {@link Instant}. */
    private static OffsetDateTime toColumnValue(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    private AuditEvent toEvent(ResultSet row, int rowNumber) throws SQLException {
        AuditEventType type = AuditEventType.valueOf(row.getString("type"));
        return new AuditEvent(
                row.getString("event_id"),
                row.getObject("occurred_at", OffsetDateTime.class).toInstant(),
                row.getString("service"),
                type,
                row.getObject("client_id", Long.class),
                row.getObject("user_id", Long.class),
                row.getString("chat_id"),
                row.getString("turn_id"),
                row.getString("trace_id"),
                jsonMapper.readValue(row.getString("payload"), type.payloadType()));
    }
}
