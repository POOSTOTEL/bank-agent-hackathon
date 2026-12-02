package by.bankagent.facade.session;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class SessionTokenCodecTest {

    private static final Instant NOW = Instant.parse("2026-11-23T10:00:00Z");
    private static final Instant EXPIRES_AT = Instant.parse("2026-11-23T22:00:00Z");
    private static final SessionPrincipal PRINCIPAL = new SessionPrincipal(
            2000000020L, 30700047L, UUID.fromString("0b9f5a52-3b0e-4e53-9f43-6f1f6a3c2d11"));

    private final SessionTokenCodec codec = codecAt(NOW, "secret-of-the-test");

    @Test
    void verifiesTheTokenItIssued() {
        String token = codec.issue(PRINCIPAL, EXPIRES_AT);

        assertThat(codec.verify(token)).contains(PRINCIPAL);
    }

    @Test
    void acceptsTheTokenUntilTheLastSecondBeforeExpiry() {
        String token = codec.issue(PRINCIPAL, EXPIRES_AT);

        assertThat(codecAt(EXPIRES_AT.minusSeconds(1), "secret-of-the-test").verify(token)).contains(PRINCIPAL);
    }

    @Test
    void rejectsTheTokenAtTheMomentOfExpiry() {
        String token = codec.issue(PRINCIPAL, EXPIRES_AT);

        assertThat(codecAt(EXPIRES_AT, "secret-of-the-test").verify(token)).isEmpty();
    }

    @Test
    void rejectsATokenSignedWithAnotherKey() {
        String token = codecAt(NOW, "another-secret").issue(PRINCIPAL, EXPIRES_AT);

        assertThat(codec.verify(token)).isEmpty();
    }

    @Test
    void rejectsATokenWhoseClientWasReplaced() {
        String token = codec.issue(PRINCIPAL, EXPIRES_AT);

        assertThat(codec.verify(token.replace("2000000020", "2000000021"))).isEmpty();
    }

    @Test
    void carriesTheSessionIdWithoutDashes() {
        String token = codec.issue(PRINCIPAL, EXPIRES_AT);

        assertThat(token).startsWith("v2.2000000020.30700047." + EXPIRES_AT.getEpochSecond()
                + ".0b9f5a523b0e4e539f436f1f6a3c2d11.");
    }

    @Test
    void rejectsATokenWhoseSessionWasReplaced() {
        String token = codec.issue(PRINCIPAL, EXPIRES_AT);

        assertThat(codec.verify(token.replace("0b9f5a523b0e4e53", "0b9f5a523b0e4e54"))).isEmpty();
    }

    @Test
    void rejectsATokenWhoseExpiryWasMovedForward() {
        String token = codec.issue(PRINCIPAL, EXPIRES_AT);
        String later = Long.toString(EXPIRES_AT.plusSeconds(3600).getEpochSecond());

        assertThat(codec.verify(token.replace(Long.toString(EXPIRES_AT.getEpochSecond()), later))).isEmpty();
    }

    @Test
    void rejectsTextThatIsNotAToken() {
        assertThat(codec.verify("")).isEmpty();
        assertThat(codec.verify("v1.2000000020.30700047.1795000000")).isEmpty();
        assertThat(codec.verify("v1.2000000020.30700047.1795000000.A")).isEmpty();
        assertThat(codec.verify("v2.2000000020.30700047.1795000000.c2lnbmF0dXJl")).isEmpty();
        assertThat(codec.verify("v2.2000000020.30700047.1795000000.0B9F5A523B0E4E539F436F1F6A3C2D11.c2ln")).isEmpty();
    }

    private static SessionTokenCodec codecAt(Instant now, String secret) {
        return new SessionTokenCodec(secret, Clock.fixed(now, ZoneOffset.UTC));
    }
}
