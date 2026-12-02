package by.bankagent.platform.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.mock.env.MockEnvironment;

class PlatformDefaultsEnvironmentPostProcessorTest {

    private final PlatformDefaultsEnvironmentPostProcessor postProcessor = new PlatformDefaultsEnvironmentPostProcessor();

    @Test
    void addsTheSharedDefaults() {
        MockEnvironment environment = new MockEnvironment();

        postProcessor.postProcessEnvironment(environment, new SpringApplication());

        assertThat(environment.getProperty("logging.structured.format.console")).isEqualTo("logstash");
        assertThat(environment.getProperty("management.tracing.sampling.probability")).isEqualTo("1.0");
        assertThat(environment.getProperty("management.endpoints.web.exposure.include")).isEqualTo("health");
        assertThat(environment.getProperty("platform.audit.enabled", Boolean.class)).isTrue();
        assertThat(environment.getProperty("platform.audit.topic")).isEqualTo("audit.events.v1");
        assertThat(environment.getProperty("platform.audit.queue-capacity", Integer.class)).isEqualTo(10_000);
        assertThat(environment.getProperty("platform.audit.send-timeout")).isEqualTo("2s");
        assertThat(environment.getProperty("platform.audit.shutdown-timeout")).isEqualTo("5s");
    }

    @Test
    void publishesHistogramsForLatencyPercentilesOfRequestsAndAgentTurns() {
        MockEnvironment environment = new MockEnvironment();

        postProcessor.postProcessEnvironment(environment, new SpringApplication());

        String histogram = "management.metrics.distribution.percentiles-histogram.";
        assertThat(environment.getProperty(histogram + "http.server.requests")).isEqualTo("true");
        assertThat(environment.getProperty(histogram + "http.client.requests")).isEqualTo("true");
        assertThat(environment.getProperty(histogram + "agent")).isEqualTo("true");
        String maximum = "management.metrics.distribution.maximum-expected-value.";
        assertThat(environment.getProperty(maximum + "agent.turn.duration")).isEqualTo("90s");
        assertThat(environment.getProperty(maximum + "agent.llm.latency")).isEqualTo("90s");
        assertThat(environment.getProperty(maximum + "agent.turn.steps")).isEqualTo("50");
    }

    @Test
    void letsTheServiceOverrideAnyDefault() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("platform.audit.topic", "audit.events.test")
                .withProperty("management.tracing.sampling.probability", "0.1");

        postProcessor.postProcessEnvironment(environment, new SpringApplication());

        assertThat(environment.getProperty("platform.audit.topic")).isEqualTo("audit.events.test");
        assertThat(environment.getProperty("management.tracing.sampling.probability")).isEqualTo("0.1");
    }

    @Test
    void turnsMetricsExportOffWhenNoCollectorIsConfigured() {
        MockEnvironment environment = new MockEnvironment();

        postProcessor.postProcessEnvironment(environment, new SpringApplication());

        assertThat(environment.getProperty("management.otlp.metrics.export.enabled")).isEqualTo("false");
    }

    @Test
    void keepsMetricsExportWhenACollectorIsConfigured() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("management.otlp.metrics.export.url", "http://otel-lgtm:4318/v1/metrics");

        postProcessor.postProcessEnvironment(environment, new SpringApplication());

        assertThat(environment.containsProperty("management.otlp.metrics.export.enabled")).isFalse();
    }

    @Test
    void keepsMetricsExportWhenTheOpenTelemetryVariableIsNotMappedYet() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("OTEL_EXPORTER_OTLP_ENDPOINT", "http://otel-lgtm:4318");

        postProcessor.postProcessEnvironment(environment, new SpringApplication());

        assertThat(environment.containsProperty("management.otlp.metrics.export.enabled")).isFalse();
    }

    @Test
    void keepsMetricsExportWhenOnlyTheMetricsEndpointVariableIsSet() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("OTEL_EXPORTER_OTLP_METRICS_ENDPOINT", "http://otel-lgtm:4318/v1/metrics");

        postProcessor.postProcessEnvironment(environment, new SpringApplication());

        assertThat(environment.containsProperty("management.otlp.metrics.export.enabled")).isFalse();
    }

    @Test
    void turnsMetricsExportOffWhenTheEndpointVariableIsBlank() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("OTEL_EXPORTER_OTLP_ENDPOINT", "");

        postProcessor.postProcessEnvironment(environment, new SpringApplication());

        assertThat(environment.getProperty("management.otlp.metrics.export.enabled")).isEqualTo("false");
    }

    @Test
    void runsAfterEveryOrderedPostProcessor() {
        assertThat(postProcessor.getOrder()).isEqualTo(Integer.MAX_VALUE);
    }
}
