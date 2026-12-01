package by.bankagent.retrieval.support;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * The service on a real PostgreSQL with pgvector, with stand-ins for {@code bank-adapter} and
 * {@code llm-service}. The database and the stand-ins are started once for all test classes;
 * every test begins with an empty counterparty index and the glossary of the migrations.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(IntegrationTest.ClockConfiguration.class)
public abstract class IntegrationTest {

    protected static final BankAdapterStub BANK_ADAPTER = new BankAdapterStub();
    protected static final FakeLlmService LLM_SERVICE = new FakeLlmService();

    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("pgvector/pgvector:0.8.7-pg17").asCompatibleSubstituteFor("postgres"))
            .withDatabaseName("bankagent")
            .withInitScript("db/init-retrieval-schema.sql");

    static {
        POSTGRES.start();
    }

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected JdbcClient jdbc;

    @Autowired
    protected MutableClock clock;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("platform.http.clients.bank-adapter.base-url", BANK_ADAPTER::baseUrl);
        registry.add("platform.http.clients.llm-service.base-url", LLM_SERVICE::baseUrl);
        registry.add("platform.audit.enabled", () -> "false");
    }

    @BeforeEach
    void startFromEmptyIndex() {
        jdbc.sql("TRUNCATE counterparty_entry, counterparty_index_state").update();
        BANK_ADAPTER.reset();
        LLM_SERVICE.reset();
        clock.reset();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ClockConfiguration {

        @Bean
        MutableClock clock() {
            return new MutableClock();
        }
    }
}
