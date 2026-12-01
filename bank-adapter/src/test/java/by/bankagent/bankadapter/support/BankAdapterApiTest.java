package by.bankagent.bankadapter.support;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Base of the tests that call the internal API of the adapter while a fake HTTP server plays the bank.
 * The server and the application context are shared by all such tests.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(BankAdapterApiTest.Fakes.class)
public abstract class BankAdapterApiTest {

    /** 00:30 of the next day in Minsk: shows that document dates follow the bank's time zone. */
    protected static final Instant NOW = Instant.parse("2026-12-01T21:30:00Z");
    protected static final String TODAY_IN_BANK = "02.12.2026";

    protected static final long CLIENT_ID = 2000000020L;
    protected static final long USER_ID = 30700047L;
    protected static final String ACCOUNT = "BY23BPSB30121962750139330010";
    protected static final String SECOND_ACCOUNT = "BY54BPSB30121692710539330020";

    protected static final WireMockServer BANK = new WireMockServer(wireMockConfig().dynamicPort());

    static {
        BANK.start();
    }

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected RecordingAuditTransport audit;

    @DynamicPropertySource
    static void bankAddress(DynamicPropertyRegistry registry) {
        registry.add("platform.http.clients.bank.base-url", BANK::baseUrl);
    }

    @BeforeEach
    void forgetEarlierCalls() {
        BANK.resetAll();
        audit.clear();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Fakes {

        @Bean
        RecordingAuditTransport auditTransport() {
            return new RecordingAuditTransport();
        }

        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }
}
