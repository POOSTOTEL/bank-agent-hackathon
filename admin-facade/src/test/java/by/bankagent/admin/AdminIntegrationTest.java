package by.bankagent.admin;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

/** The admin facade over MockMvc with stand-ins for {@code audit-service} and {@code agent-processor}. */
@SpringBootTest(properties = "platform.audit.enabled=false")
@AutoConfigureMockMvc
public abstract class AdminIntegrationTest {

    // Started once per JVM: the cached Spring context keeps the ports it was configured with.
    protected static final WireMockServer AUDIT_SERVICE = startedStandIn();
    protected static final WireMockServer AGENT = startedStandIn();

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected JsonMapper json;

    @BeforeEach
    void resetStandIns() {
        AUDIT_SERVICE.resetAll();
        AGENT.resetAll();
    }

    @DynamicPropertySource
    static void downstreamServices(DynamicPropertyRegistry registry) {
        registry.add("platform.http.clients.audit-service.base-url", () -> "http://localhost:" + AUDIT_SERVICE.port());
        registry.add("platform.http.clients.agent-processor.base-url", () -> "http://localhost:" + AGENT.port());
    }

    private static WireMockServer startedStandIn() {
        WireMockServer server = new WireMockServer(wireMockConfig().dynamicPort());
        server.start();
        return server;
    }
}
