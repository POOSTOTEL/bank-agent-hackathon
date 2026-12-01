package by.bankagent.audit.ingest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import by.bankagent.audit.JournalStand;
import by.bankagent.audit.SampleEvents;
import by.bankagent.audit.journal.AuditJournal;
import by.bankagent.contracts.audit.AuditEvent;
import by.bankagent.contracts.audit.AuditEventPage;
import by.bankagent.contracts.audit.AuditEventType;
import by.bankagent.contracts.audit.AuditServiceApi;
import by.bankagent.platform.audit.AuditEventJson;
import io.micrometer.core.instrument.MeterRegistry;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.header.Header;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

/** Events are published the way the services publish them: bytes of the contract's JSON, keyed by chat. */
class AuditIngestTest extends JournalStand {

    private static final Duration INGEST_WAIT = Duration.ofSeconds(60);
    private static final String EVENTS = "/internal/v1/events";
    /** Long enough for several attempts of the listener: the first repeat comes after one second. */
    private static final Duration FAILED_ATTEMPTS_TIME = Duration.ofSeconds(4);

    private static KafkaProducer<String, byte[]> producer;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuditJournal journal;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private MeterRegistry meters;

    @BeforeAll
    static void openProducer() {
        producer = new KafkaProducer<>(
                Map.of(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers()),
                new StringSerializer(), new ByteArraySerializer());
    }

    @AfterAll
    static void closeProducer() {
        producer.close();
    }

    @Test
    void anEventPublishedToTheTopicIsReturnedByTheApi() throws Exception {
        String chatId = SampleEvents.newId("chat");
        AuditEvent event = SampleEvents.event().type(AuditEventType.PAYMENT_CONFIRMED)
                .client(SampleEvents.newClientId()).chat(chatId).build();

        publish(chatId, AuditEventJson.write(event));

        await().atMost(INGEST_WAIT).untilAsserted(() ->
                mockMvc.perform(get(EVENTS + "/{eventId}", event.eventId())).andExpect(status().isOk()));
        assertThat(pageOfChat(chatId)).isEqualTo(new AuditEventPage(List.of(event), null));
    }

    @Test
    void aRedeliveredEventIsStoredOnce() throws Exception {
        String chatId = SampleEvents.newId("chat");
        AuditEvent event = SampleEvents.event().chat(chatId).at(NOW.minusSeconds(30)).build();
        AuditEvent marker = SampleEvents.event().chat(chatId).at(NOW.minusSeconds(10)).build();
        double duplicatesBefore = counted("duplicate");

        publish(chatId, AuditEventJson.write(event));
        publish(chatId, AuditEventJson.write(event));
        publish(chatId, AuditEventJson.write(marker));

        awaitStored(marker);
        assertThat(pageOfChat(chatId).items()).containsExactly(marker, event);
        await().atMost(INGEST_WAIT).untilAsserted(() ->
                assertThat(counted("duplicate") - duplicatesBefore).isEqualTo(1.0));
    }

    @Test
    void anUnreadableRecordGoesToTheDeadLetterTopicAndReadingContinues() {
        String chatId = SampleEvents.newId("chat");
        byte[] broken = "{\"eventId\": \"broken".getBytes(StandardCharsets.UTF_8);
        AuditEvent following = SampleEvents.event().chat(chatId).build();
        double deadLettersBefore = counted("dead_letter");

        RecordMetadata source = publish(chatId, broken);
        publish(chatId, AuditEventJson.write(following));

        awaitStored(following);
        ConsumerRecord<String, byte[]> deadLetter = deadLetterOf(chatId);
        assertThat(deadLetter.value()).isEqualTo(broken);
        assertThat(deadLetter.partition()).isEqualTo(source.partition());
        assertThat(header(deadLetter, KafkaHeaders.DLT_ORIGINAL_TOPIC)).contains(AuditServiceApi.TOPIC);
        assertThat(header(deadLetter, KafkaHeaders.DLT_EXCEPTION_MESSAGE)).isPresent();
        assertThat(header(deadLetter, KafkaHeaders.DLT_EXCEPTION_STACKTRACE)).isEmpty();
        assertThat(counted("dead_letter") - deadLettersBefore).isEqualTo(1.0);
    }

    @Test
    void aRecordWithAnUnknownEventTypeGoesToTheDeadLetterTopic() {
        String chatId = SampleEvents.newId("chat");
        String json = new String(AuditEventJson.write(SampleEvents.event().chat(chatId).build()), StandardCharsets.UTF_8);
        byte[] unknownType = json.replace("USER_MESSAGE", "PAYMENT_STOLEN").getBytes(StandardCharsets.UTF_8);
        AuditEvent following = SampleEvents.event().chat(chatId).build();

        publish(chatId, unknownType);
        publish(chatId, AuditEventJson.write(following));

        awaitStored(following);
        assertThat(deadLetterOf(chatId).value()).isEqualTo(unknownType);
        assertThat(journal.find(following.eventId())).contains(following);
    }

    @Test
    void aRecordWithoutAnEventGoesToTheDeadLetterTopic() {
        String emptyKey = SampleEvents.newId("chat");
        String nullKey = SampleEvents.newId("chat");
        AuditEvent following = SampleEvents.event().chat(emptyKey).build();

        publish(emptyKey, null);
        publish(nullKey, "null".getBytes(StandardCharsets.UTF_8));
        publish(emptyKey, AuditEventJson.write(following));

        awaitStored(following);
        assertThat(deadLetterOf(emptyKey).value()).isNull();
        assertThat(deadLetterOf(nullKey).value()).asString().isEqualTo("null");
    }

    @Test
    void anEventTheJournalRefusesGoesToTheDeadLetterTopicWithTheReason() {
        String chatId = SampleEvents.newId("chat");
        AuditEvent fromFarFuture = SampleEvents.event().chat(chatId).at(Instant.parse("2031-01-01T00:00:00Z")).build();
        AuditEvent following = SampleEvents.event().chat(chatId).build();

        publish(chatId, AuditEventJson.write(fromFarFuture));
        publish(chatId, AuditEventJson.write(following));

        awaitStored(following);
        ConsumerRecord<String, byte[]> deadLetter = deadLetterOf(chatId);
        assertThat(AuditEventJson.read(deadLetter.value())).isEqualTo(fromFarFuture);
        assertThat(header(deadLetter, KafkaHeaders.DLT_EXCEPTION_MESSAGE))
                .hasValueSatisfying(reason -> assertThat(reason).contains("OUTSIDE_ACCEPTED_PERIOD"));
        assertThat(journal.find(fromFarFuture.eventId())).isEmpty();
    }

    @Test
    void aBatchThatCouldNotBeWrittenIsRepeatedUntilTheJournalIsAvailableAgain() throws SQLException {
        String chatId = SampleEvents.newId("chat");
        AuditEvent event = SampleEvents.event().chat(chatId).build();
        double deadLettersBefore = counted("dead_letter");

        asSuperuser("ALTER TABLE audit.audit_event RENAME TO audit_event_unavailable");
        try {
            publish(chatId, AuditEventJson.write(event));
            await().during(FAILED_ATTEMPTS_TIME).atMost(INGEST_WAIT).until(() -> asSuperuser(
                    "SELECT 1 FROM audit.audit_event_unavailable WHERE event_id = '" + event.eventId() + "'") == 0);
        } finally {
            asSuperuser("ALTER TABLE audit.audit_event_unavailable RENAME TO audit_event");
        }

        awaitStored(event);
        assertThat(counted("dead_letter")).isEqualTo(deadLettersBefore);
    }

    private static RecordMetadata publish(String key, byte @Nullable [] value) {
        try {
            return producer.send(new ProducerRecord<>(AuditServiceApi.TOPIC, key, value)).get(30, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while publishing", interrupted);
        } catch (Exception failure) {
            throw new IllegalStateException("The record was not published", failure);
        }
    }

    /** Makes the journal unavailable from outside the service; returns the number of rows the statement gave. */
    private static int asSuperuser(String sql) throws SQLException {
        try (Connection connection = DriverManager.getConnection(
                        POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
                Statement statement = connection.createStatement()) {
            if (!statement.execute(sql)) {
                return 0;
            }
            int rows = 0;
            try (ResultSet result = statement.getResultSet()) {
                while (result.next()) {
                    rows++;
                }
            }
            return rows;
        }
    }

    private void awaitStored(AuditEvent event) {
        await().atMost(INGEST_WAIT).untilAsserted(() -> assertThat(journal.find(event.eventId())).contains(event));
    }

    private AuditEventPage pageOfChat(String chatId) throws Exception {
        byte[] body = mockMvc.perform(get(EVENTS).param("chatId", chatId))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        return jsonMapper.readValue(body, AuditEventPage.class);
    }

    private double counted(String result) {
        return meters.counter("audit.ingest.events", "result", result).count();
    }

    /** Reads the dead-letter topic from the beginning until the only record with the key is found. */
    private static ConsumerRecord<String, byte[]> deadLetterOf(String key) {
        Map<String, Object> config = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, SampleEvents.newId("dead-letter-reader"),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        List<ConsumerRecord<String, byte[]>> found = new ArrayList<>();
        try (KafkaConsumer<String, byte[]> consumer =
                new KafkaConsumer<>(config, new StringDeserializer(), new ByteArrayDeserializer())) {
            consumer.subscribe(List.of(AuditServiceApi.DEAD_LETTER_TOPIC));
            await().atMost(INGEST_WAIT).until(() -> {
                consumer.poll(Duration.ofMillis(500)).forEach(record -> {
                    if (key.equals(record.key())) {
                        found.add(record);
                    }
                });
                return !found.isEmpty();
            });
            consumer.poll(Duration.ofSeconds(1)).forEach(record -> {
                if (key.equals(record.key())) {
                    found.add(record);
                }
            });
        }
        assertThat(found).hasSize(1);
        return found.getFirst();
    }

    private static Optional<String> header(ConsumerRecord<String, byte[]> record, String name) {
        Header header = record.headers().lastHeader(name);
        return header == null ? Optional.empty() : Optional.of(new String(header.value(), StandardCharsets.UTF_8));
    }
}
