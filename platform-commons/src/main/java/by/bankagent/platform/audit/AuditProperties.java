package by.bankagent.platform.audit;

import java.time.Duration;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param enabled          false turns publishing off: events are dropped silently (local runs, tests)
 * @param bootstrapServers Kafka brokers; mandatory while {@code enabled}
 * @param topic            topic of audit events
 * @param queueCapacity    events waiting for delivery; further events are dropped with a warning
 * @param sendTimeout      how long one delivery may wait for an unavailable broker
 * @param shutdownTimeout  how long the service waits on shutdown for queued events to be delivered
 */
@ConfigurationProperties("platform.audit")
public record AuditProperties(
        boolean enabled,
        @Nullable String bootstrapServers,
        String topic,
        int queueCapacity,
        Duration sendTimeout,
        Duration shutdownTimeout) {
}
