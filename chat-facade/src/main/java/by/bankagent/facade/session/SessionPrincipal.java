package by.bankagent.facade.session;

/**
 * Who a request is made for, as stated by a valid session token.
 *
 * @param userId bank user the client acts as
 */
public record SessionPrincipal(long clientId, long userId) {
}
