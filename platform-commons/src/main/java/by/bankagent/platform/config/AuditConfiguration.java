package by.bankagent.platform.config;

import java.time.Clock;

import by.bankagent.platform.audit.AuditProperties;
import by.bankagent.platform.audit.AuditPublisher;
import by.bankagent.platform.audit.AuditTransport;
import by.bankagent.platform.audit.AuditTransports;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.tracing.Tracer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AuditProperties.class)
class AuditConfiguration {

    private static final String SERVICE_NAME_PROPERTY = "spring.application.name";
    private static final String UNNAMED_SERVICE = "application";

    @Bean
    @ConditionalOnMissingBean
    AuditTransport auditTransport(
            AuditProperties properties, Environment environment, ObjectProvider<MeterRegistry> meters) {
        return AuditTransports.create(
                properties, serviceName(environment), meters.getIfAvailable(SimpleMeterRegistry::new));
    }

    @Bean
    @ConditionalOnMissingBean
    AuditPublisher auditPublisher(
            AuditTransport transport, Clock clock, Environment environment, ObjectProvider<Tracer> tracer) {
        return new AuditPublisher(transport, clock, serviceName(environment), tracer);
    }

    private static String serviceName(Environment environment) {
        return environment.getProperty(SERVICE_NAME_PROPERTY, UNNAMED_SERVICE);
    }
}
