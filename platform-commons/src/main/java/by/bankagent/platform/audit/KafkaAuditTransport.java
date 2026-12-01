package by.bankagent.platform.audit;

import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import by.bankagent.contracts.audit.AuditEvent;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.Producer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Writes audit events to Kafka from a single background thread. The calling thread only puts the
 * event into a bounded queue, so an unavailable broker neither delays nor fails a business operation
 * and does not prevent the service from starting: the producer is created on the first delivery.
 */
final class KafkaAuditTransport implements AuditTransport, AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(KafkaAuditTransport.class);

    private static final String METRIC = "audit.events";
    private static final String RESULT_TAG = "result";
    private static final String WORKER_THREAD = "audit-publisher";
    /** Keeps the client's "broker not available" warnings rare while Kafka is down. */
    private static final long RECONNECT_BACKOFF_MS = 1_000;
    private static final long RECONNECT_BACKOFF_MAX_MS = 30_000;

    private final AuditProperties properties;
    private final String clientId;
    private final ExecutorService worker;
    private final Counter published;
    private final Counter failed;
    private final Counter dropped;

    private @Nullable Producer<String, byte[]> producer;

    KafkaAuditTransport(AuditProperties properties, String clientId, MeterRegistry meters) {
        this.properties = properties;
        this.clientId = clientId;
        this.worker = new ThreadPoolExecutor(
                1, 1, 0, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(properties.queueCapacity()),
                task -> {
                    Thread thread = new Thread(task, WORKER_THREAD);
                    thread.setDaemon(true);
                    return thread;
                });
        this.published = meters.counter(METRIC, RESULT_TAG, "published");
        this.failed = meters.counter(METRIC, RESULT_TAG, "failed");
        this.dropped = meters.counter(METRIC, RESULT_TAG, "dropped");
    }

    @Override
    public void send(AuditEvent event) {
        try {
            worker.execute(() -> deliver(event));
        } catch (RejectedExecutionException queueFullOrClosed) {
            dropped.increment();
            log.warn("Audit event {} {} dropped: the delivery queue is full or closed", event.type(), event.eventId());
        }
    }

    /** Stops accepting events and waits for the queued ones for at most the shutdown timeout. */
    @Override
    public void close() {
        worker.shutdown();
        try {
            if (!worker.awaitTermination(properties.shutdownTimeout().toMillis(), TimeUnit.MILLISECONDS)) {
                log.warn("Audit events still queued at shutdown were not delivered");
                worker.shutdownNow();
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            worker.shutdownNow();
        }
        closeProducer();
    }

    private void deliver(AuditEvent event) {
        try {
            ProducerRecord<String, byte[]> record =
                    new ProducerRecord<>(properties.topic(), partitionKey(event), AuditEventJson.write(event));
            producer().send(record, (metadata, failure) -> {
                if (failure == null) {
                    published.increment();
                } else {
                    reportFailure(event, failure);
                }
            });
        } catch (RuntimeException failure) {
            reportFailure(event, failure);
        }
    }

    private void reportFailure(AuditEvent event, Exception failure) {
        failed.increment();
        log.warn("Audit event {} {} was not delivered to Kafka: {}", event.type(), event.eventId(), failure.toString());
    }

    /** Events of one chat keep their order; events outside a chat are grouped by client. */
    private static String partitionKey(AuditEvent event) {
        if (event.chatId() != null) {
            return event.chatId();
        }
        return event.clientId() != null ? event.clientId().toString() : event.eventId();
    }

    private Producer<String, byte[]> producer() {
        if (producer == null) {
            producer = new KafkaProducer<>(producerConfig(), new StringSerializer(), new ByteArraySerializer());
        }
        return producer;
    }

    private Map<String, Object> producerConfig() {
        return Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, String.valueOf(properties.bootstrapServers()),
                ProducerConfig.CLIENT_ID_CONFIG, clientId + "-audit",
                ProducerConfig.ACKS_CONFIG, "all",
                ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true,
                ProducerConfig.MAX_BLOCK_MS_CONFIG, properties.sendTimeout().toMillis(),
                ProducerConfig.RECONNECT_BACKOFF_MS_CONFIG, RECONNECT_BACKOFF_MS,
                ProducerConfig.RECONNECT_BACKOFF_MAX_MS_CONFIG, RECONNECT_BACKOFF_MAX_MS);
    }

    private void closeProducer() {
        if (producer != null) {
            producer.close(properties.shutdownTimeout());
            producer = null;
        }
    }
}
