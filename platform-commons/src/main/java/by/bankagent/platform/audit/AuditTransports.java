package by.bankagent.platform.audit;

import io.micrometer.core.instrument.MeterRegistry;

/** Chooses the audit transport by configuration. */
public final class AuditTransports {

    private AuditTransports() {
    }

    /**
     * @param serviceName used as the Kafka client id
     * @return the Kafka transport, or one that drops every event when audit is disabled
     */
    public static AuditTransport create(AuditProperties properties, String serviceName, MeterRegistry meters) {
        if (!properties.enabled()) {
            return event -> {
            };
        }
        String bootstrapServers = properties.bootstrapServers();
        if (bootstrapServers == null || bootstrapServers.isBlank()) {
            throw new IllegalStateException(
                    "platform.audit.bootstrap-servers is not set; set it or disable audit with platform.audit.enabled=false");
        }
        return new KafkaAuditTransport(properties, serviceName, meters);
    }
}
