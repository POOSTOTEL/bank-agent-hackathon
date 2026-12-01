package by.bankagent.facade.session;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Issues and verifies session tokens. A token is {@code v1.<clientId>.<userId>.<expiresAtEpochSecond>.<signature>},
 * the signature being HMAC-SHA256 of everything before it. Nothing is stored on the server.
 */
public class SessionTokenCodec {

    private static final String ALGORITHM = "HmacSHA256";
    private static final String VERSION = "v1";
    private static final Pattern TOKEN = Pattern.compile("(v1\\.(\\d{1,18})\\.(\\d{1,18})\\.(\\d{1,12}))\\.([A-Za-z0-9_-]+)");

    private final SecretKeySpec key;
    private final Clock clock;

    public SessionTokenCodec(String secret, Clock clock) {
        this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM);
        this.clock = clock;
    }

    /** The token expires at {@code expiresAt} truncated to the second. */
    public String issue(SessionPrincipal principal, Instant expiresAt) {
        String payload = String.join(".", VERSION, Long.toString(principal.clientId()),
                Long.toString(principal.userId()), Long.toString(expiresAt.getEpochSecond()));
        return payload + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(sign(payload));
    }

    /** Empty when the token is malformed, signed with another key or expired. */
    public Optional<SessionPrincipal> verify(String token) {
        Matcher matcher = TOKEN.matcher(token);
        if (!matcher.matches() || !signatureMatches(matcher.group(1), matcher.group(5))) {
            return Optional.empty();
        }
        Instant expiresAt = Instant.ofEpochSecond(Long.parseLong(matcher.group(4)));
        if (!clock.instant().isBefore(expiresAt)) {
            return Optional.empty();
        }
        return Optional.of(new SessionPrincipal(Long.parseLong(matcher.group(2)), Long.parseLong(matcher.group(3))));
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
