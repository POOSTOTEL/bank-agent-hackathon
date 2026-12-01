package by.bankagent.facade.chat;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Position in the history of a chat: messages older than it make the next page. Opaque to the UI.
 *
 * @param createdAt creation time of the oldest message already returned, with microsecond precision
 * @param sequence  its sequence number, which orders messages created at the same instant
 */
public record MessageCursor(Instant createdAt, long sequence) {

    private static final Pattern DECODED = Pattern.compile("(-?[0-9]{1,18}):([0-9]{1,18})");
    private static final long MICROS_PER_SECOND = 1_000_000;
    private static final long NANOS_PER_MICRO = 1_000;

    public String encode() {
        String plain = ChronoUnit.MICROS.between(Instant.EPOCH, createdAt) + ":" + sequence;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(plain.getBytes(StandardCharsets.UTF_8));
    }

    /** Empty when the text is not a cursor produced by {@link #encode()}. */
    public static Optional<MessageCursor> decode(String encoded) {
        Matcher matcher;
        try {
            matcher = DECODED.matcher(new String(Base64.getUrlDecoder().decode(encoded), StandardCharsets.UTF_8));
        } catch (IllegalArgumentException notBase64) {
            return Optional.empty();
        }
        if (!matcher.matches()) {
            return Optional.empty();
        }
        long micros = Long.parseLong(matcher.group(1));
        Instant createdAt = Instant.ofEpochSecond(
                Math.floorDiv(micros, MICROS_PER_SECOND), Math.floorMod(micros, MICROS_PER_SECOND) * NANOS_PER_MICRO);
        return Optional.of(new MessageCursor(createdAt, Long.parseLong(matcher.group(2))));
    }
}
