package by.bankagent.facade.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MessageCursorTest {

    @Test
    void survivesEncodingWithMicrosecondPrecision() {
        MessageCursor cursor = new MessageCursor(Instant.parse("2026-11-30T23:59:59.999999Z"), 4217);

        assertThat(MessageCursor.decode(cursor.encode())).contains(cursor);
    }

    @Test
    void survivesEncodingForMomentBeforeTheEpoch() {
        MessageCursor cursor = new MessageCursor(Instant.parse("1969-12-31T23:59:59.000001Z"), 1);

        assertThat(MessageCursor.decode(cursor.encode())).contains(cursor);
    }

    @Test
    void encodesToTextSafeForQueryString() {
        String encoded = new MessageCursor(Instant.parse("2026-12-01T00:00:00Z"), 9_000_000_000L).encode();

        assertThat(encoded).matches("[A-Za-z0-9_-]+");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "not a cursor", "MTIzNDU2", "YWJjOmRlZg", "MTIzOg", "MToyOjM"})
    void refusesTextItDidNotProduce(String text) {
        assertThat(MessageCursor.decode(text)).isEmpty();
    }
}
