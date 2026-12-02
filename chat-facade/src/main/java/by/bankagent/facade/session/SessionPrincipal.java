package by.bankagent.facade.session;

import java.util.UUID;

/**
 * Who a request is made for, as stated by a valid session token.
 *
 * @param userId    bank user the client acts as
 * @param sessionId sign-in the token was issued for; the client is occupied by it
 */
public record SessionPrincipal(long clientId, long userId, UUID sessionId) {
}
