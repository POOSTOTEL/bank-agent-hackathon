package by.bankagent.facade.session;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Issues and verifies session tokens. A token is
 * {@code v2.<clientId>.<userId>.<expiresAtEpochSecond>.<sessionId>.<signature>}, the session id being a UUID without
 * dashes and the signature HMAC-SHA256 of everything before it. Whether the session still occupies its client is
 * checked separately, by {@link ClientOccupancy}.
 */
public class SessionTokenCodec {

    private static final String ALGORITHM = "HmacSHA256";
    private static final String VERSION = "v2";
    private static final Pattern TOKEN = Pattern.compile(
            "(v2\\.(\\d{1,18})\\.(\\d{1,18})\\.(\\d{1,12})\\.([0-9a-f]{32}))\\.([A-Za-z0-9_-]+)");

    private final SecretKeySpec key;
    private final Clock clock;

    public SessionTokenCodec(String secret, Clock clock) {
        this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM);
        this.clock = clock;
    }

    /** The token expires at {@code expiresAt} truncated to the second. */
    public String issue(SessionPrincipal principal, Instant expiresAt) {
        String payload = String.join(".", VERSION, Long.toString(principal.clientId()),
                Long.toString(principal.userId()), Long.toString(expiresAt.getEpochSecond()),
                principal.sessionId().toString().replace("-", ""));
        return payload + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(sign(payload));
    }

    /** Empty when the token is malformed, signed with another key or expired. */
    public Optional<SessionPrincipal> verify(String token) {
        Matcher matcher = TOKEN.matcher(token);
        if (!matcher.matches() || !signatureMatches(matcher.group(1), matcher.group(6))) {
            return Optional.empty();
        }
        Instant expiresAt = Instant.ofEpochSecond(Long.parseLong(matcher.group(4)));
        if (!clock.instant().isBefore(expiresAt)) {
            return Optional.empty();
        }
        return Optional.of(new SessionPrincipal(
                Long.parseLong(matcher.group(2)), Long.parseLong(matcher.group(3)), sessionId(matcher.group(5))));
    }

    private static UUID sessionId(String hex) {
        return new UUID(Long.parseUnsignedLong(hex.substring(0, 16), 16), Long.parseUnsignedLong(hex.substring(16), 16));
    }

    private boolean signatureMatches(String payload, String encodedSignature) {
        try {
            return MessageDigest.isEqual(sign(payload), Base64.getUrlDecoder().decode(encodedSignature));
        } catch (IllegalArgumentException notBase64) {
            return false;
        }
    }

    private byte[] sign(String payload) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            return mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException | InvalidKeyException unusableKey) {
            throw new IllegalStateException("Session tokens cannot be signed with " + ALGORITHM, unusableKey);
        }
    }
}
