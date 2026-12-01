package by.bankagent.contracts.audit;

import java.time.Instant;

import org.jspecify.annotations.Nullable;

/**
 * One record of the audit journal, as published to Kafka and returned by {@code audit-service}.
 * In JSON {@code payload} is a plain object whose shape is defined by {@code type}.
 *
 * @param eventId UUID assigned by the publisher; redelivery of the same id creates no duplicate
 * @param service name of the publishing service, for example {@code payment-processor}
 * @param traceId W3C trace id of the request the event belongs to
 */
public record AuditEvent(
        String eventId,
        Instant occurredAt,
        String service,
        AuditEventType type,
        @Nullable Long clientId,
        @Nullable Long userId,
        @Nullable String chatId,
        @Nullable String turnId,
        @Nullable String traceId,
        AuditPayload payload) {

    public AuditEvent {
        if (!type.payloadType().isInstance(payload)) {
            throw new IllegalArgumentException("Audit event " + type + " requires a payload of type "
                    + type.payloadType().getSimpleName() + ", got " + payload.getClass().getSimpleName());
        }
    }
}
