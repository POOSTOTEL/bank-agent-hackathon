package by.bankagent.audit.journal;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Base64;

import by.bankagent.contracts.audit.AuditEvent;

/**
 * Position in the journal ordered from new to old: the page that follows starts right after this event.
 * The event id breaks the tie between events of the same instant.
 */
public record EventCursor(Instant occurredAt, String eventId) {

    private static final char SEPARATOR = '|';

    public static EventCursor after(AuditEvent event) {
        return new EventCursor(event.occurredAt(), event.eventId());
    }

    /** Opaque form for the {@code cursor} parameter. */
    public String encode() {
        String plain = occurredAt.toString() + SEPARATOR + eventId;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(plain.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * @throws IllegalArgumentException when the text was not produced by {@link #encode()}
     */
    public static EventCursor decode(String encoded) {
        String plain = new String(Base64.getUrlDecoder().decode(encoded), StandardCharsets.UTF_8);
        int separator = plain.indexOf(SEPARATOR);
        if (separator <= 0 || separator == plain.length() - 1) {
            throw new IllegalArgumentException("Cursor has no event position");
        }
        try {
            return new EventCursor(Instant.parse(plain.substring(0, separator)), plain.substring(separator + 1));
        } catch (DateTimeParseException invalidInstant) {
            throw new IllegalArgumentException("Cursor has no valid instant", invalidInstant);
        }
    }
}
