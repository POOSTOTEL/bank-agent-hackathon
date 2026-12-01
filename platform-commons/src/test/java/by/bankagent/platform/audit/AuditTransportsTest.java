package by.bankagent.platform.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import by.bankagent.contracts.audit.AuditEventType;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class AuditTransportsTest {

    @Test
    void dropsEventsSilentlyWhenAuditIsDisabled() {
        AuditTransport transport = AuditTransports.create(properties(false, null), "platform-test", new SimpleMeterRegistry());

        assertThat(transport).isNotInstanceOf(KafkaAuditTransport.class);
        assertThatCode(() -> transport.send(AuditEvents.ofType(AuditEventType.USER_MESSAGE))).doesNotThrowAnyException();
    }

    @Test
    void writesToKafkaWhenAuditIsEnabled() {
        AuditTransport transport =
                AuditTransports.create(properties(true, "localhost:9092"), "platform-test", new SimpleMeterRegistry());

        assertThat(transport).isInstanceOf(KafkaAuditTransport.class);
        ((KafkaAuditTransport) transport).close();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "  "})
    void refusesToStartEnabledAuditWithoutBrokers(String bootstrapServers) {
        assertThatThrownBy(() -> AuditTransports.create(
                properties(true, bootstrapServers), "platform-test", new SimpleMeterRegistry()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("platform.audit.bootstrap-servers");
    }

    private static AuditProperties properties(boolean enabled, String bootstrapServers) {
        return new AuditProperties(
                enabled, bootstrapServers, "audit.events.v1", 10, Duration.ofSeconds(1), Duration.ofSeconds(1));
    }
}
