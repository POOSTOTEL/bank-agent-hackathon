package by.bankagent.bankadapter.bank;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import by.bankagent.bankadapter.BankAdapterProperties;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Issues the JWT the bank expects in {@code Authorization}: HS256 with the claim {@code clientId},
 * by which the bank limits access to the data of one client.
 */
@Component
class BankTokenIssuer {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final Map<String, String> HEADER = Map.of("alg", "HS256", "typ", "JWT");
    private static final String CLIENT_ID_CLAIM = "clientId";
    private static final String ISSUED_AT_CLAIM = "iat";
    private static final String EXPIRES_AT_CLAIM = "exp";

    private final BankAdapterProperties.Token settings;
    private final Clock clock;
    private final JsonMapper mapper = JsonMapper.builder().build();
    private final Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();

    BankTokenIssuer(BankAdapterProperties properties, Clock clock) {
        this.settings = properties.token();
        this.clock = clock;
    }

    String tokenFor(long clientId) {
        Instant now = clock.instant();
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put(CLIENT_ID_CLAIM, clientId);
        claims.put(ISSUED_AT_CLAIM, now.getEpochSecond());
        claims.put(EXPIRES_AT_CLAIM, now.plus(settings.ttl()).getEpochSecond());
        String signedPart = encode(mapper.writeValueAsBytes(HEADER)) + "." + encode(mapper.writeValueAsBytes(claims));
        return signedPart + "." + encode(sign(signedPart));
    }

    private byte[] sign(String signedPart) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(settings.signingSecret().getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            return mac.doFinal(signedPart.getBytes(StandardCharsets.US_ASCII));
        } catch (NoSuchAlgorithmException | InvalidKeyException unusableKey) {
            throw new IllegalStateException("Cannot sign the bank token with " + HMAC_ALGORITHM, unusableKey);
        }
    }

    private String encode(byte[] bytes) {
        return encoder.encodeToString(bytes);
    }
}
