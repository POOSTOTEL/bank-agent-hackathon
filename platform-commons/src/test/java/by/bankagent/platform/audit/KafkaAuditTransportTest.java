package by.bankagent.platform.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.awaitility.Awaitility.await;

import java.io.IOException;
import java.net.ServerSocket;
import java.time.Duration;

import by.bankagent.contracts.audit.AuditEventType;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Behaviour of the transport while Kafka cannot be reached: the caller must not notice. */
class KafkaAuditTransportTest {

    private static final Duration SEND_TIMEOUT = Duration.ofMillis(700);
    private static final Duration CALLER_PATIENCE = Duration.ofMillis(200);
    private static final Duration DELIVERY_WAIT = Duration.ofSeconds(10);

    private final MeterRegistry meters = new SimpleMeterRegistry();
    private KafkaAuditTransport transport;

    @AfterEach
    void closeTransport() {
        if (transport != null) {
            transport.close();
        }
    }

    @Test
    void returnsAtOnceAndCountsAFailureWhenKafkaIsUnavailable() {
        transport = unreachableKafka(10);

        long startedAt = System.nanoTime();
        assertThatCode(() -> transport.send(AuditEvents.ofType(AuditEventType.PAYMENT_CONFIRMED)))
                .doesNotThrowAnyException();
        Duration callerWaited = Duration.ofNanos(System.nanoTime() - startedAt);

        assertThat(callerWaited).isLessThan(CALLER_PATIENCE);
        await().atMost(DELIVERY_WAIT).untilAsserted(() -> assertThat(count("failed")).isEqualTo(1.0));
        assertThat(count("published")).isZero();
        assertThat(count("dropped")).isZero();
    }

    @Test
    void dropsEventsBeyondTheQueueCapacityInsteadOfBlockingTheCaller() {
        transport = unreachableKafka(1);

        long startedAt = System.nanoTime();
        for (int index = 0; index < 5; index++) {
            transport.send(AuditEvents.ofType(AuditEventType.USER_MESSAGE));
        }
        Duration callerWaited = Duration.ofNanos(System.nanoTime() - startedAt);

        assertThat(callerWaited).isLessThan(CALLER_PATIENCE);
        assertThat(count("dropped")).isEqualTo(3.0);
        await().atMost(DELIVERY_WAIT).untilAsserted(() -> assertThat(count("failed")).isEqualTo(2.0));
    }

    @Test
    void dropsAnEventSentAfterShutdown() {
        transport = unreachableKafka(10);
        transport.close();

        assertThatCode(() -> transport.send(AuditEvents.ofType(AuditEventType.ERROR))).doesNotThrowAnyException();

        assertThat(count("dropped")).isEqualTo(1.0);
    }

    private KafkaAuditTransport unreachableKafka(int queueCapacity) {
        AuditProperties properties = new AuditProperties(
                true, "localhost:" + closedPort(), "audit.events.v1", queueCapacity, SEND_TIMEOUT, Duration.ofSeconds(2));
        return new KafkaAuditTransport(properties, "platform-test", meters);
    }

    private double count(String result) {
        return meters.counter("audit.events", "result", result).count();
    }

    private static int closedPort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot reserve a port", failure);
        }
    }
}
