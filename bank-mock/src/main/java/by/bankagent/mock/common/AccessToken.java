package by.bankagent.mock.common;

import org.jspecify.annotations.Nullable;

/**
 * Caller identity taken from the bearer token. A token without the {@code clientId} claim belongs
 * to a trusted system and is not restricted to one client.
 */
public record AccessToken(@Nullable Long clientId) {

    public static final String REQUEST_ATTRIBUTE = "bankMock.accessToken";

    public boolean allows(long requestedClientId) {
        return clientId == null || clientId == requestedClientId;
    }
}
