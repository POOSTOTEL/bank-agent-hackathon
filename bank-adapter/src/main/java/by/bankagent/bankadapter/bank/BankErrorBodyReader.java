package by.bankagent.bankadapter.bank;

import java.io.IOException;

import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.RestClient;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reads both error formats of the bank. The common one keeps the text in {@code message}; the balance
 * method nests {@code code} and {@code message} into the object {@code error}.
 */
final class BankErrorBodyReader implements RestClient.ResponseSpec.ErrorHandler {

    private static final String ERROR = "error";
    private static final String CODE = "code";
    private static final String MESSAGE = "message";

    private final JsonMapper mapper = JsonMapper.builder().build();

    @Override
    public void handle(HttpRequest request, ClientHttpResponse response) throws IOException {
        throw read(response.getStatusCode().value(), response.getBody().readAllBytes());
    }

    BankErrorResponse read(int status, byte[] body) {
        JsonNode root = parse(body);
        JsonNode codedError = root.path(ERROR);
        if (codedError.isObject()) {
            return new BankErrorResponse(status, text(codedError.path(CODE)), text(codedError.path(MESSAGE)));
        }
        return new BankErrorResponse(status, null, text(root.path(MESSAGE)));
    }

    private JsonNode parse(byte[] body) {
        try {
            return mapper.readTree(body);
        } catch (JacksonException notJson) {
            return mapper.missingNode();
        }
    }

    private static @Nullable String text(JsonNode node) {
        return node.isString() && !node.asString().isBlank() ? node.asString() : null;
    }
}
