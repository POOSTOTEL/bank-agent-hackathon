package by.bankagent.mock.support;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

public final class BankRequests {

    public static final String REQUEST_ID = "8f14e45f-ea9a-4b1e-9b2d-1a2b3c4d5e6f";
    public static final String REQUEST_ID_HEADER = "X-Request-ID";
    public static final String IDEMPOTENCY_KEY_HEADER = "X-Idempotency-Key";

    private static final String SERVICE_TOKEN = "Bearer " + jwt("{\"sub\":\"bank-adapter\"}");

    private BankRequests() {
    }

    public static MockHttpServletRequestBuilder asService(MockHttpServletRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, SERVICE_TOKEN).header(REQUEST_ID_HEADER, REQUEST_ID);
    }

    public static MockHttpServletRequestBuilder asClient(long clientId, MockHttpServletRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, tokenOf(clientId)).header(REQUEST_ID_HEADER, REQUEST_ID);
    }

    public static MockHttpServletRequestBuilder withJson(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    public static MockHttpServletRequestBuilder idempotent(MockHttpServletRequestBuilder request) {
        return request.header(IDEMPOTENCY_KEY_HEADER, UUID.randomUUID().toString());
    }

    public static String tokenOf(long clientId) {
        return "Bearer " + jwt("{\"sub\":\"user\",\"clientId\":" + clientId + "}");
    }

    private static String jwt(String payload) {
        return encode("{\"alg\":\"none\"}") + "." + encode(payload) + ".signature";
    }

    private static String encode(String json) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }
}
