package by.bankagent.facade.support;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import by.bankagent.contracts.agent.AgentReply;
import by.bankagent.contracts.payment.PaymentIntent;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.client.WireMock;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Runs the whole facade against PostgreSQL and Redis in containers and stand-ins for the services it
 * calls. Requests go through MockMvc with every filter of the application in place.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(FacadeIntegrationTest.TestBeans.class)
public abstract class FacadeIntegrationTest {

    protected static final WireMockServer AGENT = TestEnvironment.AGENT;
    protected static final WireMockServer PAYMENTS = TestEnvironment.PAYMENTS;
    protected static final WireMockServer BANK_ADAPTER = TestEnvironment.BANK_ADAPTER;
    protected static final WireMockServer AUDIT_SERVICE = TestEnvironment.AUDIT_SERVICE;
    protected static final FakeSpeechService SPEECH = TestEnvironment.SPEECH;

    protected static final String TURNS = "/internal/v1/turns";
    protected static final String EVENTS = "/internal/v1/events";
    protected static final String PROBLEM_JSON = "application/problem+json";

    private static final OpenApiSchema FACADE_SCHEMA = OpenApiSchema.facade();

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected JsonMapper json;

    @Autowired
    protected RecordingAuditTransport audit;

    @Autowired
    protected MutableClock clock;

    @Autowired
    protected JdbcClient jdbc;

    @DynamicPropertySource
    static void environment(DynamicPropertyRegistry registry) {
        TestEnvironment.register(registry);
    }

    @BeforeEach
    void resetSurroundings() {
        TestEnvironment.resetStandIns();
        audit.clear();
        clock.reset();
        jdbc.sql("delete from client_occupancy").update();
        BANK_ADAPTER.stubFor(WireMock.get(urlEqualTo("/internal/v1/clients/" + Fixtures.CLIENT_ID))
                .willReturn(okJson(json.writeValueAsString(Fixtures.profile(Fixtures.CLIENT_ID, "ИП Васин")))));
        BANK_ADAPTER.stubFor(WireMock.get(urlEqualTo("/internal/v1/clients/" + Fixtures.OTHER_CLIENT_ID))
                .willReturn(okJson(json.writeValueAsString(Fixtures.profile(Fixtures.OTHER_CLIENT_ID, "ИП Петров")))));
        BANK_ADAPTER.stubFor(WireMock.get(urlEqualTo("/internal/v1/clients/" + Fixtures.UNKNOWN_TO_BANK_CLIENT_ID))
                .willReturn(problem(404, "CLIENT_NOT_FOUND", "Клиент не найден в банке.", false)));
    }

    /** Signs in as the demo client and returns the value of the {@code Authorization} header. */
    protected String signIn(long clientId) throws Exception {
        JsonNode session = body(mvc.perform(post("/api/v1/sessions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientId\": " + clientId + "}"))
                .andExpect(status().isCreated())
                .andReturn());
        return "Bearer " + session.get("token").asString();
    }

    protected String createChat(String authorization) throws Exception {
        return body(mvc.perform(post("/api/v1/chats").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isCreated())
                .andReturn()).get("chatId").asString();
    }

    protected MockHttpServletRequestBuilder messageRequest(String authorization, String chatId, String text) {
        return post("/api/v1/chats/{chatId}/messages", chatId)
                .header(HttpHeaders.AUTHORIZATION, authorization)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("text", text)));
    }

    protected JsonNode sendMessage(String authorization, String chatId, String text) throws Exception {
        return body(mvc.perform(messageRequest(authorization, chatId, text)).andExpect(status().isOk()).andReturn());
    }

    protected void agentAnswersTurnWith(AgentReply reply) {
        AGENT.stubFor(WireMock.post(urlEqualTo(TURNS)).willReturn(okJson(json.writeValueAsString(reply))));
    }

    protected void agentAnswersEventWith(AgentReply reply) {
        AGENT.stubFor(WireMock.post(urlEqualTo(EVENTS)).willReturn(okJson(json.writeValueAsString(reply))));
    }

    protected void paymentProcessorHas(PaymentIntent intent) {
        PAYMENTS.stubFor(WireMock.get(urlEqualTo("/internal/v1/payment-intents/" + intent.intentId()))
                .willReturn(okJson(json.writeValueAsString(intent))));
    }

    /** An error response of one of our services, in the ProblemDetail form of the platform. */
    protected ResponseDefinitionBuilder problem(int status, String code, String detail, boolean retryable) {
        return aResponse()
                .withStatus(status)
                .withHeader(HttpHeaders.CONTENT_TYPE, PROBLEM_JSON)
                .withBody(json.writeValueAsString(Map.of(
                        "type", "about:blank", "title", code, "status", status, "detail", detail,
                        "code", code, "retryable", retryable)));
    }

    protected JsonNode body(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    /** Fails when the document does not conform to the named schema of {@code facade.yaml}. */
    protected static void assertConformsTo(String schemaName, JsonNode document) {
        assertThat(FACADE_SCHEMA.violations(schemaName, document))
                .as("violations of schema %s by %s", schemaName, document)
                .isEmpty();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestBeans {

        @Bean
        MutableClock clock() {
            return new MutableClock();
        }

        @Bean
        RecordingAuditTransport auditTransport() {
            return new RecordingAuditTransport();
        }
    }
}
