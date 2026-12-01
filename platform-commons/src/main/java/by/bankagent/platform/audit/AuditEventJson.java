package by.bankagent.platform.audit;

import java.time.Instant;

import by.bankagent.contracts.audit.AuditEvent;
import by.bankagent.contracts.audit.AuditEventType;
import by.bankagent.contracts.audit.AuditPayload;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.JacksonModule;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.deser.std.StdDeserializer;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;

/**
 * JSON form of an audit event: the wire format of the Kafka topic and of the {@code audit-service} API.
 * The event is written as a plain object; on reading, the record of {@code payload} is chosen by {@code type}.
 */
public final class AuditEventJson {

    private static final JsonMapper MAPPER = JsonMapper.builder().addModule(module()).build();

    private AuditEventJson() {
    }

    public static byte[] write(AuditEvent event) {
        return MAPPER.writeValueAsBytes(event);
    }

    /**
     * @throws tools.jackson.core.JacksonException when the bytes are not an audit event of a known type
     */
    public static AuditEvent read(byte[] json) {
        return MAPPER.readValue(json, AuditEvent.class);
    }

    /** Lets any Jackson mapper read {@link AuditEvent}; registered in the application context by the platform. */
    public static JacksonModule module() {
        return new SimpleModule("audit-event").addDeserializer(AuditEvent.class, new AuditEventDeserializer());
    }

    private static final class AuditEventDeserializer extends StdDeserializer<AuditEvent> {

        private AuditEventDeserializer() {
            super(AuditEvent.class);
        }

        @Override
        public AuditEvent deserialize(JsonParser parser, DeserializationContext context) {
            JsonNode node = context.readTree(parser);
            AuditEventType type = required(node, "type", AuditEventType.class, context);
            AuditPayload payload = required(node, "payload", type.payloadType(), context);
            return new AuditEvent(
                    required(node, "eventId", String.class, context),
                    required(node, "occurredAt", Instant.class, context),
                    required(node, "service", String.class, context),
                    type,
                    optional(node, "clientId", Long.class, context),
                    optional(node, "userId", Long.class, context),
                    optional(node, "chatId", String.class, context),
                    optional(node, "turnId", String.class, context),
                    optional(node, "traceId", String.class, context),
                    payload);
        }

        private static <T> T required(JsonNode node, String field, Class<T> type, DeserializationContext context) {
            T value = optional(node, field, type, context);
            if (value == null) {
                return context.reportInputMismatch(AuditEvent.class, "Audit event has no '%s'", field);
            }
            return value;
        }

        private static <T> @Nullable T optional(
                JsonNode node, String field, Class<T> type, DeserializationContext context) {
            JsonNode value = node.get(field);
            return value == null || value.isNull() ? null : context.readTreeAsValue(value, type);
        }
    }
}
