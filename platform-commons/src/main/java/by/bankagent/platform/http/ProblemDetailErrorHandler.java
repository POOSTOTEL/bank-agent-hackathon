package by.bankagent.platform.http;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.contracts.common.ProblemProperties;
import by.bankagent.platform.error.ApiException;
import by.bankagent.platform.error.RemoteErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.RestClient;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Turns an error response of another service into an {@link ApiException} that keeps the remote code,
 * status, retryability, localized text and extension members. A response that is not a ProblemDetail
 * of our contract becomes {@code DEPENDENCY_UNAVAILABLE}.
 */
final class ProblemDetailErrorHandler implements RestClient.ResponseSpec.ErrorHandler {

    private static final Logger log = LoggerFactory.getLogger(ProblemDetailErrorHandler.class);

    private static final String DETAIL = "detail";
    private static final Set<String> STANDARD_MEMBERS = Set.of(
            "type", "title", "status", DETAIL, "instance",
            ProblemProperties.CODE, ProblemProperties.RETRYABLE, ProblemProperties.TRACE_ID);
    private static final TypeReference<Map<String, Object>> JSON_OBJECT = new TypeReference<>() {
    };

    private final JsonMapper mapper = JsonMapper.builder().build();

    @Override
    public void handle(HttpRequest request, ClientHttpResponse response) throws IOException {
        int status = response.getStatusCode().value();
        byte[] body = response.getBody().readAllBytes();
        Map<String, Object> problem = parse(body);
        if (!(problem.get(ProblemProperties.CODE) instanceof String code)) {
            log.warn("{} {} answered {} without a ProblemDetail of our contract",
                    request.getMethod(), request.getURI(), status);
            throw new ApiException(CommonErrorCode.DEPENDENCY_UNAVAILABLE);
        }
        boolean retryable = Boolean.TRUE.equals(problem.get(ProblemProperties.RETRYABLE));
        String detail = problem.get(DETAIL) instanceof String text ? text : code;
        throw ApiException.remote(new RemoteErrorCode(code, status, retryable), detail, extensionMembers(problem));
    }

    private Map<String, Object> parse(byte[] body) {
        try {
            return mapper.readValue(body, JSON_OBJECT);
        } catch (JacksonException notJsonObject) {
            return Map.of();
        }
    }

    private static Map<String, Object> extensionMembers(Map<String, Object> problem) {
        Map<String, Object> extensions = new LinkedHashMap<>(problem);
        extensions.keySet().removeAll(STANDARD_MEMBERS);
        return extensions;
    }
}
