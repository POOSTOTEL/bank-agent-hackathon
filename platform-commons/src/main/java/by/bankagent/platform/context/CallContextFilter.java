package by.bankagent.platform.context;

import java.io.IOException;

import by.bankagent.contracts.common.HeaderNames;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Fills {@link CallContext} from the cross-cutting headers for the duration of a request and returns
 * the request id to the caller. A missing or malformed {@code X-Request-ID} is replaced by a new UUID.
 */
public class CallContextFilter extends OncePerRequestFilter implements Ordered {

    /** After the tracing filter, so that the trace of the request already exists. */
    static final int ORDER = Ordered.HIGHEST_PRECEDENCE + 10;

    @Override
    public int getOrder() {
        return ORDER;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        CallContext.bindInbound(
                request.getHeader(HeaderNames.REQUEST_ID),
                request.getHeader(HeaderNames.CLIENT_ID),
                request.getHeader(HeaderNames.USER_ID),
                request.getHeader(HeaderNames.CHAT_ID),
                request.getHeader(HeaderNames.TURN_ID));
        CallContext.requestId().ifPresent(requestId -> response.setHeader(HeaderNames.REQUEST_ID, requestId));
        try {
            chain.doFilter(request, response);
        } finally {
            CallContext.clear();
        }
    }
}
