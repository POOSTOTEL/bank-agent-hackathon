package by.bankagent.bankadapter.bank;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import by.bankagent.bankadapter.support.TestSettings;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class BankTokenIssuerTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

    private final BankTokenIssuer issuer = new BankTokenIssuer(TestSettings.PROPERTIES, Clock.fixed(NOW, ZoneOffset.UTC));
    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test
    void issuesAJwtWithTheClientIdClaimAndTheConfiguredLifetime() {
        String[] parts = issuer.tokenFor(2000000020L).split("\\.");

        assertThat(parts).hasSize(3);
        JsonNode header = mapper.readTree(Base64.getUrlDecoder().decode(parts[0]));
        assertThat(header.get("alg").asString()).isEqualTo("HS256");
        assertThat(header.get("typ").asString()).isEqualTo("JWT");
        JsonNode claims = mapper.readTree(Base64.getUrlDecoder().decode(parts[1]));
        assertThat(claims.get("clientId").isIntegralNumber()).isTrue();
        assertThat(claims.get("clientId").asLong()).isEqualTo(2000000020L);
        assertThat(claims.get("iat").asLong()).isEqualTo(NOW.getEpochSecond());
        assertThat(claims.get("exp").asLong()).isEqualTo(NOW.plus(TestSettings.TOKEN_TTL).getEpochSecond());
    }

    @Test
    void signsTheTokenWithTheConfiguredSecret() throws Exception {
        String token = issuer.tokenFor(2000000020L);
        String signedPart = token.substring(0, token.lastIndexOf('.'));
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(TestSettings.SIGNING_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String expected = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(mac.doFinal(signedPart.getBytes(StandardCharsets.US_ASCII)));

        assertThat(token.substring(token.lastIndexOf('.') + 1)).isEqualTo(expected);
        assertThat(token).doesNotContain("=", "+", "/");
    }

    @Test
    void issuesDifferentTokensForDifferentClients() {
        assertThat(issuer.tokenFor(2000000020L)).isNotEqualTo(issuer.tokenFor(2000000021L));
    }
}
