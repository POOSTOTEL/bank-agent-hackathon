package by.bankagent.platform.config;

import io.opentelemetry.api.OpenTelemetry;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Active only when an OTLP endpoint for logs is set, which {@code OTEL_EXPORTER_OTLP_ENDPOINT} does. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty("management.opentelemetry.logging.export.otlp.endpoint")
class OtlpLogExportConfiguration {

    @Bean
    OtlpLogAppender otlpLogAppender(OpenTelemetry openTelemetry) {
        return new OtlpLogAppender(openTelemetry);
    }
}
