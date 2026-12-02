package by.bankagent.admin.health;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.lessThan;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {"platform.audit.enabled=false", "admin-facade.health-timeout=500ms"})
@AutoConfigureMockMvc
class ServiceHealthApiTest {

    private static final String HEALTH = "/api/admin/v1/services/health";
    private static final String ACTUATOR_HEALTH = "/actuator/health";
    private static final long SLOW_RESPONSE_MS = 3_000;

    @RegisterExtension
    static final WireMockExtension SERVICES = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    @Autowired
    private MockMvc mockMvc;

    @DynamicPropertySource
    static void serviceUrls(DynamicPropertyRegistry registry) {
        String base = "http://localhost:" + SERVICES.getPort();
        registry.add("admin-facade.services.chat-facade", () -> base + "/chat-facade" + ACTUATOR_HEALTH);
        registry.add("admin-facade.services.agent-processor", () -> base + "/agent-processor" + ACTUATOR_HEALTH);
        registry.add("admin-facade.services.payment-processor", () -> base + "/payment-processor" + ACTUATOR_HEALTH);
        registry.add("admin-facade.services.forecast-processor", () -> base + "/forecast-processor" + ACTUATOR_HEALTH);
        registry.add("admin-facade.services.retrieval-processor", () -> base + "/retrieval-processor" + ACTUATOR_HEALTH);
        registry.add("admin-facade.services.bank-adapter", () -> base + "/bank-adapter" + ACTUATOR_HEALTH);
        registry.add("admin-facade.services.audit-service", () -> base + "/audit-service" + ACTUATOR_HEALTH);
        registry.add("admin-facade.services.llm-service", () -> base + "/llm-service/health");
    }

    @Test
    void reportsDownServiceWithoutFailingTheWholeAnswer() throws Exception {
        for (String service : new String[] {"chat-facade", "agent-processor", "payment-processor",
                "forecast-processor", "retrieval-processor", "audit-service"}) {
            SERVICES.stubFor(WireMock.get(urlEqualTo("/" + service + ACTUATOR_HEALTH)).willReturn(okJson("{\"status\":\"UP\"}")));
        }
        SERVICES.stubFor(WireMock.get(urlEqualTo("/llm-service/health")).willReturn(okJson("{\"status\":\"UP\"}")));
        SERVICES.stubFor(WireMock.get(urlEqualTo("/bank-adapter" + ACTUATOR_HEALTH))
                .willReturn(aResponse().withStatus(503).withBody("{\"status\":\"DOWN\"}")));

        warmUp();

        mockMvc.perform(get(HEALTH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(8))
                .andExpect(jsonPath("$[0].service").value("chat-facade"))
                .andExpect(jsonPath("$[0].state").value("UP"))
                .andExpect(jsonPath("$[1].service").value("agent-processor"))
                .andExpect(jsonPath("$[1].state").value("UP"))
                .andExpect(jsonPath("$[5].service").value("bank-adapter"))
                .andExpect(jsonPath("$[5].state").value("DOWN"))
                .andExpect(jsonPath("$[6].service").value("audit-service"))
                .andExpect(jsonPath("$[6].state").value("UP"))
                .andExpect(jsonPath("$[7].service").value("llm-service"))
                .andExpect(jsonPath("$[7].state").value("UP"))
                .andExpect(jsonPath("$[0].latencyMs").value(greaterThanOrEqualTo(0)));
    }

    @Test
    void reportsTimeoutAsDown() throws Exception {
        for (String service : new String[] {"chat-facade", "agent-processor", "payment-processor",
                "forecast-processor", "retrieval-processor", "bank-adapter", "audit-service"}) {
            SERVICES.stubFor(WireMock.get(urlEqualTo("/" + service + ACTUATOR_HEALTH)).willReturn(okJson("{\"status\":\"UP\"}")));
        }
        SERVICES.stubFor(WireMock.get(urlEqualTo("/llm-service/health")).willReturn(okJson("{\"status\":\"UP\"}")
                .withFixedDelay((int) SLOW_RESPONSE_MS)));

        warmUp();

        mockMvc.perform(get(HEALTH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[7].service").value("llm-service"))
                .andExpect(jsonPath("$[7].state").value("DOWN"))
                .andExpect(jsonPath("$[7].latencyMs").value(greaterThanOrEqualTo(500)))
                .andExpect(jsonPath("$[7].latencyMs").value(lessThan((int) SLOW_RESPONSE_MS)))
                .andExpect(jsonPath("$[0].state").value("UP"));
    }

    // The first call pays for class loading and connection setup, which can exceed the short test timeout.
    private void warmUp() throws Exception {
        mockMvc.perform(get(HEALTH)).andExpect(status().isOk());
    }
}
