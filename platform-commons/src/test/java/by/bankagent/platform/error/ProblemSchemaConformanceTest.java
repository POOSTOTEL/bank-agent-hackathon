package by.bankagent.platform.error;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import by.bankagent.platform.support.TestApplication;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.dataformat.yaml.YAMLMapper;

/**
 * Every branch of the shared handler must answer with a body that fits the {@code Problem} schema
 * published in the OpenAPI contracts: services are not allowed to shape error responses themselves.
 */
@SpringBootTest(classes = TestApplication.class)
@AutoConfigureMockMvc
class ProblemSchemaConformanceTest {

    private static final List<String> CONTRACTS = List.of("openapi/facade.yaml", "openapi/llm-service.yaml");
    private static final String BLANK_TYPE = "about:blank";

    @Autowired
    private MockMvc mockMvc;

    static Stream<Arguments> failingRequests() {
        List<Named<MockHttpServletRequestBuilder>> requests = List.of(
                Named.of("ApiException with a common code", get("/probe/failures/common")),
                Named.of("ApiException with extension members", get("/probe/failures/extension")),
                Named.of("error passed on from another service", get("/probe/failures/remote")),
                Named.of("unexpected exception", get("/probe/failures/unexpected")),
                Named.of("invalid request body", post("/probe/orders")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \" \", \"count\": 0}")),
                Named.of("invalid request parameter", get("/probe/orders").param("limit", "101")),
                Named.of("violation raised by a validated bean", get("/probe/pages").param("limit", "0")),
                Named.of("malformed body", post("/probe/orders")
                        .contentType(MediaType.APPLICATION_JSON).content("{not json")),
                Named.of("unknown address", get("/probe/nowhere")),
                Named.of("unsupported method", post("/probe/context")));
        return requests.stream().flatMap(request -> CONTRACTS.stream().map(contract -> Arguments.of(request, contract)));
    }

    @ParameterizedTest(name = "{0} fits Problem of {1}")
    @MethodSource("failingRequests")
    void answersWithABodyThatFitsTheProblemSchema(MockHttpServletRequestBuilder request, String contract)
            throws Exception {
        JsonNode schema = problemSchema(contract);

        String body = mockMvc.perform(request).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode problem = JsonMapper.shared().readTree(body);

        assertThat(problem.propertyNames()).containsAll(textValues(schema.get("required")));
        for (Map.Entry<String, JsonNode> member : problem.properties()) {
            JsonNode declared = schema.get("properties").get(member.getKey());
            if (declared != null && declared.has("type")) {
                assertThat(textValues(declared.get("type")))
                        .as("type of member '%s'", member.getKey())
                        .contains(jsonSchemaType(member.getValue()));
            }
        }
        assertThat(problem.get("type").asString()).isEqualTo(BLANK_TYPE);
    }

    private static JsonNode problemSchema(String contract) throws IOException {
        try (InputStream yaml = Thread.currentThread().getContextClassLoader().getResourceAsStream(contract)) {
            assertThat(yaml).as("contract %s on the classpath", contract).isNotNull();
            return new YAMLMapper().readTree(yaml).get("components").get("schemas").get("Problem");
        }
    }

    /** A schema keyword that holds either one string or a list of strings. */
    private static List<String> textValues(JsonNode node) {
        List<String> values = new ArrayList<>();
        if (node.isArray()) {
            node.forEach(item -> values.add(item.asString()));
        } else {
            values.add(node.asString());
        }
        return values;
    }

    private static String jsonSchemaType(JsonNode value) {
        return switch (value.getNodeType()) {
            case STRING -> "string";
            case BOOLEAN -> "boolean";
            case NUMBER -> value.isIntegralNumber() ? "integer" : "number";
            case ARRAY -> "array";
            case OBJECT, POJO -> "object";
            case NULL, MISSING -> "null";
            case BINARY -> "string";
        };
    }
}
