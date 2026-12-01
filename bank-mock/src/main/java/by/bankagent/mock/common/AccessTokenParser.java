package by.bankagent.mock.common;

import java.util.Base64;

import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Reads the bearer token. The signature is not verified: the mock only needs the caller's client. */
@Component
class AccessTokenParser {

    private static final String BEARER_PREFIX = "Bearer ";
    private static final String CLIENT_ID_CLAIM = "clientId";

    private final ObjectMapper objectMapper;

    AccessTokenParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    AccessToken parse(@Nullable String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith(BEARER_PREFIX)) {
            throw ApiException.unauthorized();
        }
        String token = authorizationHeader.substring(BEARER_PREFIX.length()).trim();
        if (token.isEmpty()) {
            throw ApiException.unauthorized();
        }
        return new AccessToken(clientIdClaim(token));
    }

    private @Nullable Long clientIdClaim(String token) {
        String[] parts = token.split("\\.");
        if (parts.length < 2) {
            return null;
        }
        try {
            JsonNode claim = objectMapper.readTree(Base64.getUrlDecoder().decode(parts[1])).get(CLIENT_ID_CLAIM);
            return claim != null && claim.isIntegralNumber() ? claim.asLong() : null;
        } catch (IllegalArgumentException | JacksonException notJwtPayload) {
            return null;
        }
    }
}
