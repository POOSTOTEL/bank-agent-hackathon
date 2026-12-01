package by.bankagent.platform.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import by.bankagent.contracts.audit.AuditEvent;
import by.bankagent.contracts.audit.AuditEventType;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

@Testcontainers
class KafkaAuditDeliveryTest {

    private static final String TOPIC = "audit.events.v1";
    private static final Duration DELIVERY_WAIT = Duration.ofSeconds(30);

    @Container
    private static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:4.3.2");

    @Test
    void deliversEventsToTheTopicKeyedByChatThenClientThenEvent() {
        MeterRegistry meters = new SimpleMeterRegistry();
        AuditProperties properties = new AuditProperties(
                true, KAFKA.getBootstrapServers(), TOPIC, 100, Duration.ofSeconds(20), Duration.ofSeconds(10));
        AuditEvent inChat = AuditEvents.ofType(AuditEventType.PAYMENT_CONFIRMED);
        AuditEvent ofClient = AuditEvents.outsideChat("e-client", AuditEvents.CLIENT_ID);
        AuditEvent anonymous = AuditEvents.outsideChat("e-anonymous", null);

        try (KafkaAuditTransport transport = new KafkaAuditTransport(properties, "platform-test", meters)) {
            transport.send(inChat);
            transport.send(ofClient);
            transport.send(anonymous);

            await().atMost(DELIVERY_WAIT).untilAsserted(() -> assertThat(
                    meters.counter("audit.events", "result", "published").count()).isEqualTo(3.0));
        }

        List<ConsumerRecord<String, byte[]>> records = readTopic(3);
        assertThat(records).extracting(ConsumerRecord::key)
                .containsExactlyInAnyOrder(AuditEvents.CHAT_ID, Long.toString(AuditEvents.CLIENT_ID), "e-anonymous");
        assertThat(records).extracting(record -> AuditEventJson.read(record.value()))
                .containsExactlyInAnyOrder(inChat, ofClient, anonymous);
        assertThat(meters.counter("audit.events", "result", "failed").count()).isZero();
    }

    private static List<ConsumerRecord<String, byte[]>> readTopic(int expected) {
        Map<String, Object> config = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "platform-test",
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        List<ConsumerRecord<String, byte[]>> records = new ArrayList<>();
        try (KafkaConsumer<String, byte[]> consumer =
                new KafkaConsumer<>(config, new StringDeserializer(), new ByteArrayDeserializer())) {
            consumer.subscribe(List.of(TOPIC));
            await().atMost(DELIVERY_WAIT).until(() -> {
                consumer.poll(Duration.ofMillis(500)).forEach(records::add);
                return records.size() >= expected;
            });
        }
        return records;
    }
}
