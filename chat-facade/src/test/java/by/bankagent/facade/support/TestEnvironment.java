package by.bankagent.facade.support;

import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * What the facade needs around it in a test: PostgreSQL and Redis in containers of the same images as
 * the stand, and stand-ins for the services it calls. Started once for all test classes.
 */
public final class TestEnvironment {

    public static final WireMockServer AGENT = startedServer();
    public static final WireMockServer PAYMENTS = startedServer();
    public static final WireMockServer BANK_ADAPTER = startedServer();
    public static final WireMockServer LLM_TITLES = startedServer();
    public static final FakeSpeechService SPEECH = new FakeSpeechService();

    public static final int AGENT_READ_TIMEOUT_MS = 1_500;
    public static final int TITLE_READ_TIMEOUT_MS = 800;
    public static final long MAX_AUDIO_BYTES = 40L * 1024 * 1024;

    /** What title requests get unless a test says otherwise, so that background title calls do not fail with 404. */
    private static final String DEFAULT_TITLE_ANSWER = """
            {"title": "Заголовок", "usage": {"profile": "default", "model": "m", "promptVersion": "chat_title_v1",
             "promptTokens": 1, "completionTokens": 1, "latencyMs": 1}}
            """;

    private static final int REDIS_PORT = 6379;

    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("pgvector/pgvector:0.8.7-pg17").asCompatibleSubstituteFor("postgres"));

    /** Fewer than the demo clients, so the limit can be reached. */
    public static final int MAX_SESSIONS = 2;

    public static final GenericContainer<?> REDIS =
            new GenericContainer<>(DockerImageName.parse("redis:8.8.4-alpine")).withExposedPorts(REDIS_PORT);

    static {
        POSTGRES.start();
        REDIS.start();
    }

    private TestEnvironment() {
    }

    public static void register(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(REDIS_PORT));
        registry.add("platform.http.clients.agent-processor.base-url", AGENT::baseUrl);
        registry.add("platform.http.clients.agent-processor.read-timeout", () -> AGENT_READ_TIMEOUT_MS + "ms");
        registry.add("platform.http.clients.payment-processor.base-url", PAYMENTS::baseUrl);
        registry.add("platform.http.clients.bank-adapter.base-url", BANK_ADAPTER::baseUrl);
        registry.add("platform.http.clients.llm-service.base-url", SPEECH::baseUrl);
        registry.add("platform.http.clients.llm-title.base-url", LLM_TITLES::baseUrl);
        registry.add("platform.http.clients.llm-title.read-timeout", () -> TITLE_READ_TIMEOUT_MS + "ms");
        registry.add("chat-facade.max-audio-size", () -> MAX_AUDIO_BYTES + "B");
        registry.add("chat-facade.demo-client-ids", () -> "2000000020,2000000021,2000000099");
        registry.add("chat-facade.occupancy.max-sessions", () -> MAX_SESSIONS);
    }

    public static void resetStandIns() {
        AGENT.resetAll();
        PAYMENTS.resetAll();
        BANK_ADAPTER.resetAll();
        LLM_TITLES.resetAll();
        LLM_TITLES.stubFor(post(urlEqualTo("/v1/chat-title")).atPriority(10).willReturn(okJson(DEFAULT_TITLE_ANSWER)));
        SPEECH.reset();
    }

    private static WireMockServer startedServer() {
        WireMockServer server = new WireMockServer(wireMockConfig().dynamicPort());
        server.start();
        return server;
    }
}
