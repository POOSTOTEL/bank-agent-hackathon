package by.bankagent.audit.journal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;

import by.bankagent.audit.SampleEvents;
import by.bankagent.contracts.audit.AuditEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class EventCursorTest {

    private static final Instant OCCURRED_AT = Instant.parse("2026-12-01T10:15:30.123456Z");

    @Test
    void pointsAtTheEventItWasTakenFrom() {
        AuditEvent event = SampleEvents.event().id("e-1").at(OCCURRED_AT).build();

        assertThat(EventCursor.after(event)).isEqualTo(new EventCursor(OCCURRED_AT, "e-1"));
    }

    @Test
    void survivesEncodingWithMicrosecondsAndSeparatorInTheId() {
        EventCursor cursor = new EventCursor(OCCURRED_AT, "id|with|separators");

        assertThat(EventCursor.decode(cursor.encode())).isEqualTo(cursor);
    }

    @Test
    void encodedFormIsSafeForAQueryParameter() {
        String encoded = new EventCursor(OCCURRED_AT, "7b0e7a52-3c3d-4f55-9a57-1f2f1c0a9d11??>>").encode();

        assertThat(encoded).matches("[A-Za-z0-9_-]+");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "not base64 at all!",
            "2026-12-01T10:15:30Z",
            "2026-12-01T10:15:30Z|",
            "|e-1",
            "yesterday|e-1"})
    void rejectsTextThatIsNotACursor(String plain) {
        String encoded = plain.contains(" ")
                ? plain
                : Base64.getUrlEncoder().withoutPadding().encodeToString(plain.getBytes(StandardCharsets.UTF_8));

        assertThatIllegalArgumentException().isThrownBy(() -> EventCursor.decode(encoded));
    }
}
