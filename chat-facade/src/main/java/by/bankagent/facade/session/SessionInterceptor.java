package by.bankagent.facade.session;

import java.util.Optional;

import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.platform.context.CallContext;
import by.bankagent.platform.error.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Admits a request of the external API only with a valid session token whose session still holds its
 * client, and makes that client and bank user the call context of the request.
 */
class SessionInterceptor implements HandlerInterceptor {

    static final String PRINCIPAL_ATTRIBUTE = SessionPrincipal.class.getName();

    private static final String BEARER_PREFIX = "Bearer ";

    private final SessionTokenCodec tokens;
    private final ClientOccupancy occupancy;

    SessionInterceptor(SessionTokenCodec tokens, ClientOccupancy occupancy) {
        this.tokens = tokens;
        this.occupancy = occupancy;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        SessionPrincipal principal = bearerToken(request)
                .flatMap(tokens::verify)
                .filter(occupancy::holds)
                .orElseThrow(() -> new ApiException(CommonErrorCode.UNAUTHORIZED));
        request.setAttribute(PRINCIPAL_ATTRIBUTE, principal);
        CallContext.bindClient(principal.clientId(), principal.userId());
        return true;
    }

    private static Optional<String> bearerToken(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            return Optional.empty();
        }
        return Optional.of(header.substring(BEARER_PREFIX.length()).trim());
    }

    /**
     * The facade is the trust boundary: identifiers a browser sends in the internal headers must not
     * reach the logs, the audit journal or the other services.
     */
    static final class UntrustedContextRemover implements HandlerInterceptor {

        @Override
        public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
            MDC.remove(CallContext.CLIENT_ID);
            MDC.remove(CallContext.USER_ID);
            MDC.remove(CallContext.CHAT_ID);
            MDC.remove(CallContext.TURN_ID);
            return true;
        }
    }
}
