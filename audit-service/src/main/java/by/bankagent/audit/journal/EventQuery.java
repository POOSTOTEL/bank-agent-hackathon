package by.bankagent.audit.journal;

import java.time.Instant;

import by.bankagent.contracts.audit.AuditEventType;
import org.jspecify.annotations.Nullable;

/**
 * Search in the journal; a null filter is not applied.
 *
 * @param from   inclusive lower bound of {@code occurredAt}
 * @param to     exclusive upper bound of {@code occurredAt}
 * @param cursor position after which the page starts; null for the newest events
 * @param limit  page size
 */
public record EventQuery(
        @Nullable Long clientId,
        @Nullable String chatId,
        @Nullable String turnId,
        @Nullable AuditEventType type,
        @Nullable Instant from,
        @Nullable Instant to,
        @Nullable String traceId,
        @Nullable EventCursor cursor,
        int limit) {
}
