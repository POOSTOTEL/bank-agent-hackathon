package by.bankagent.platform.config;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.stream.Stream;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.util.StringUtils;

/**
 * Adds {@code platform-defaults.properties} as the lowest-priority property source, so that every
 * service gets the same observability and audit settings and can still override any of them.
 */
public class PlatformDefaultsEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    private static final String SOURCE_NAME = "platformDefaults";
    private static final String DEFAULTS_RESOURCE = "platform-defaults.properties";
    private static final String METRICS_EXPORT_URL = "management.otlp.metrics.export.url";
    private static final String METRICS_EXPORT_ENABLED = "management.otlp.metrics.export.enabled";
    /**
     * Spring Boot maps these variables onto {@link #METRICS_EXPORT_URL} in a post-processor without an order,
     * so it may run after this one: the variables are checked as well as the mapped property.
     */
    private static final String OTLP_ENDPOINT_VARIABLE = "OTEL_EXPORTER_OTLP_ENDPOINT";
    private static final String OTLP_METRICS_ENDPOINT_VARIABLE = "OTEL_EXPORTER_OTLP_METRICS_ENDPOINT";

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        Map<String, Object> defaults = new HashMap<>();
        loadDefaults().forEach((name, value) -> defaults.put(name.toString(), value));
        // Traces and logs are exported only when an endpoint is set; the metrics registry would otherwise
        // push to localhost and log a failure every minute on a stand without a collector.
        if (!metricsCollectorConfigured(environment)) {
            defaults.put(METRICS_EXPORT_ENABLED, "false");
        }
        environment.getPropertySources().addLast(new MapPropertySource(SOURCE_NAME, defaults));
    }

    private static boolean metricsCollectorConfigured(ConfigurableEnvironment environment) {
        return Stream.of(METRICS_EXPORT_URL, OTLP_METRICS_ENDPOINT_VARIABLE, OTLP_ENDPOINT_VARIABLE)
                .anyMatch(name -> StringUtils.hasText(environment.getProperty(name)));
    }

    private static Properties loadDefaults() {
        try {
            return PropertiesLoaderUtils.loadProperties(new ClassPathResource(DEFAULTS_RESOURCE));
        } catch (IOException failure) {
            throw new UncheckedIOException("Cannot read " + DEFAULTS_RESOURCE, failure);
        }
    }
}
