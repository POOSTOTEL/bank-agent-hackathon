package by.bankagent.agent.support;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import by.bankagent.contracts.agent.AgentProcessorApi;
import by.bankagent.contracts.agent.AgentReply;
import by.bankagent.contracts.agent.ConversationMessage;
import by.bankagent.contracts.agent.DialogEventRequest;
import by.bankagent.contracts.agent.TurnRequest;
import by.bankagent.contracts.common.HeaderNames;
import com.github.tomakehurst.wiremock.WireMockServer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.json.JsonMapper;

/**
 * The service as it runs in production, with real PostgreSQL and Redis and fake HTTP neighbours.
 * The containers and the application context are shared by all tests; every test uses its own chat.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestBeans.class)
public abstract class IntegrationTest {

    private static final int REDIS_PORT = 6379;

    // The images the stand already uses, so that tests download nothing.
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("pgvector/pgvector:0.8.7-pg17").asCompatibleSubstituteFor("postgres"));
    private static final GenericContainer<?> REDIS =
            new GenericContainer<>(DockerImageName.parse("redis:8.8.4-alpine")).withExposedPorts(REDIS_PORT);
    protected static final WireMockServer NEIGHBOURS = new WireMockServer(options().dynamicPort());

    static {
        POSTGRES.start();
        REDIS.start();
        NEIGHBOURS.start();
    }

    @Autowired
    protected MockMvc mockMvc;
    @Autowired
    protected JsonMapper json;
    @Autowired
    protected RecordingAuditTransport audit;
    @Autowired
    protected TestClock clock;
    @Autowired
    protected JdbcClient jdbc;

    protected Fakes fakes;
    protected String chatId;

    @DynamicPropertySource
    static void stand(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(REDIS_PORT));
        for (String client : List.of(
                "llm-service", "retrieval-processor", "payment-processor", "forecast-processor", "bank-adapter")) {
            registry.add("platform.http.clients." + client + ".base-url", NEIGHBOURS::baseUrl);
        }
    }

    @BeforeEach
    void freshFakes() {
        NEIGHBOURS.resetAll();
        audit.clear();
        clock.reset();
        fakes = new Fakes(NEIGHBOURS, json);
        fakes.glossaryFinds();
        fakes.profileIsKnown();
        chatId = "chat-" + UUID.randomUUID();
    }

    protected LlmScript llmScript() {
        return new LlmScript(NEIGHBOURS, json);
    }

    protected AgentReply turn(String text, ConversationMessage... history) throws Exception {
        return reply(postTurn(new TurnRequest(TestData.CLIENT_ID, chatId, text, null, List.of(history))));
    }

    protected ResultActions postTurn(TurnRequest request) throws Exception {
        return mockMvc.perform(post(AgentProcessorApi.TURNS)
                .contentType(MediaType.APPLICATION_JSON)
                .header(HeaderNames.CLIENT_ID, TestData.CLIENT_ID)
                .header(HeaderNames.USER_ID, TestData.USER_ID)
                .header(HeaderNames.CHAT_ID, request.chatId())
                .content(json.writeValueAsString(request)));
    }

    protected AgentReply event(DialogEventRequest event) throws Exception {
        return reply(mockMvc.perform(post(AgentProcessorApi.EVENTS)
                .contentType(MediaType.APPLICATION_JSON)
                .header(HeaderNames.CLIENT_ID, TestData.CLIENT_ID)
                .header(HeaderNames.USER_ID, TestData.USER_ID)
                .content(json.writeValueAsString(event))));
    }

    protected AgentReply reply(ResultActions response) throws Exception {
        MvcResult result = response.andReturn();
        if (result.getResponse().getStatus() != 200) {
            throw new AssertionError("Expected 200, got " + result.getResponse().getStatus() + ": "
                    + result.getResponse().getContentAsString());
        }
        return json.readValue(result.getResponse().getContentAsString(StandardCharsets.UTF_8), AgentReply.class);
    }
}
