package by.bankagent.mock.common;

import java.util.Map;
import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

/** Enforces what every bank API method requires: bearer token, request id, idempotency key, client access. */
@Component
public class ContractInterceptor implements HandlerInterceptor {

    private static final String CLIENT_ID_PATH_VARIABLE = "id";

    private final AccessTokenParser tokenParser;

    ContractInterceptor(AccessTokenParser tokenParser) {
        this.tokenParser = tokenParser;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod method)) {
            return true;
        }
        BankEndpoint endpoint = method.getMethodAnnotation(BankEndpoint.class);
        if (endpoint == null) {
            return true;
        }
        BankOperation operation = endpoint.value();
        request.setAttribute(BankOperation.REQUEST_ATTRIBUTE, operation);

        String requestId = request.getHeader(RequestHeaders.REQUEST_ID);
        if (isUuid(requestId)) {
            response.setHeader(RequestHeaders.REQUEST_ID, requestId);
        }
        AccessToken token = tokenParser.parse(request.getHeader(HttpHeaders.AUTHORIZATION));
        requireUuidHeader(RequestHeaders.REQUEST_ID, requestId);
        if (operation.requiresIdempotencyKey()) {
            requireUuidHeader(RequestHeaders.IDEMPOTENCY_KEY, request.getHeader(RequestHeaders.IDEMPOTENCY_KEY));
        }
        requireAccessToRequestedClient(token, request);
        request.setAttribute(AccessToken.REQUEST_ATTRIBUTE, token);
        return true;
    }

    private static void requireUuidHeader(String name, @Nullable String value) {
        if (!isUuid(value)) {
            throw ApiException.badRequest("Отсутствует или некорректен обязательный заголовок " + name);
        }
    }

    private static boolean isUuid(@Nullable String value) {
        if (value == null) {
            return false;
        }
        try {
            UUID.fromString(value);
            return true;
        } catch (IllegalArgumentException notUuid) {
            return false;
        }
    }

    @SuppressWarnings("unchecked")
    private static void requireAccessToRequestedClient(AccessToken token, HttpServletRequest request) {
        Map<String, String> pathVariables =
                (Map<String, String>) request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        String requestedClient = pathVariables == null ? null : pathVariables.get(CLIENT_ID_PATH_VARIABLE);
        if (requestedClient == null || !requestedClient.chars().allMatch(Character::isDigit)) {
            return;
        }
        if (!token.allows(Long.parseLong(requestedClient))) {
            throw ApiException.forbidden("Недостаточно прав доступа к данным клиента id=" + requestedClient);
        }
    }
}
