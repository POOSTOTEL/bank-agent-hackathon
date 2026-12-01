package by.bankagent.payment.support;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;

import java.time.Duration;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.json.JsonMapper;

/**
 * The whole service against a real PostgreSQL and a fake HTTP server standing in for
 * {@code bank-adapter} and {@code retrieval-processor}. Time and the audit journal are under the test's control.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ServiceTestConfiguration.class)
public abstract class ServiceTest {

    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("pgvector/pgvector:0.8.7-pg17").asCompatibleSubstituteFor("postgres"))
            // Several services build and test on the same machine at once: a loaded Docker starts slowly.
            .withStartupTimeout(Duration.ofMinutes(3));

    protected static final WireMockServer NEIGHBOURS = new WireMockServer(options().dynamicPort());

    static {
        POSTGRES.start();
        NEIGHBOURS.start();
    }

    @Autowired
    protected MockMvc mockMvc;
    @Autowired
    protected JdbcClient jdbc;
    @Autowired
    protected JsonMapper json;
    @Autowired
    protected MutableClock clock;
    @Autowired
    protected RecordingAuditTransport audit;

    protected BankAdapterFake bank;
    protected PaymentApi api;

    @DynamicPropertySource
    static void serviceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("platform.http.clients.bank-adapter.base-url", NEIGHBOURS::baseUrl);
        registry.add("platform.http.clients.retrieval-processor.base-url", NEIGHBOURS::baseUrl);
    }

    @BeforeEach
    void startFromCleanState() {
        NEIGHBOURS.resetAll();
        jdbc.sql("TRUNCATE payment_intent_event, payment_intent").update();
        audit.clear();
        clock.reset();
        bank = new BankAdapterFake(NEIGHBOURS, json);
        api = new PaymentApi(mockMvc, json);
    }
}
