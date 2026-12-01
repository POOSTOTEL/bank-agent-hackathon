package by.bankagent.audit.ingest;

import java.time.Duration;

import by.bankagent.contracts.audit.AuditServiceApi;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.common.TopicPartition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer.HeaderNames.HeadersToAdd;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.listener.RetryListener;
import org.springframework.util.backoff.ExponentialBackOff;

@Configuration(proxyBeanMethods = false)
class IngestConfiguration {

    private static final Logger log = LoggerFactory.getLogger(IngestConfiguration.class);

    private static final Duration RETRY_INITIAL_INTERVAL = Duration.ofSeconds(1);
    private static final Duration RETRY_MAX_INTERVAL = Duration.ofSeconds(30);
    private static final double RETRY_MULTIPLIER = 2.0;

    /**
     * Publishes the original key and value with headers naming the source record and the reason.
     * The partition number is kept, so dead letters of one chat stay in order.
     */
    @Bean
    DeadLetterPublishingRecoverer deadLetters(KafkaOperations<?, ?> kafka) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(kafka,
                (record, reason) -> new TopicPartition(AuditServiceApi.DEAD_LETTER_TOPIC, record.partition()));
        recoverer.setFailIfSendResultIsError(true);
        recoverer.excludeHeader(HeadersToAdd.EX_STACKTRACE);
        return recoverer;
    }

    /**
     * A batch that failed is repeated without a limit of attempts: the journal must not skip events
     * while the database or the broker is unavailable.
     */
    @Bean
    DefaultErrorHandler ingestErrorHandler() {
        ExponentialBackOff backOff = new ExponentialBackOff(RETRY_INITIAL_INTERVAL.toMillis(), RETRY_MULTIPLIER);
        backOff.setMaxInterval(RETRY_MAX_INTERVAL.toMillis());
        DefaultErrorHandler handler = new DefaultErrorHandler(backOff);
        handler.setRetryListeners(new RetryListener() {

            @Override
            public void failedDelivery(ConsumerRecord<?, ?> record, Exception failure, int attempt) {
                log.warn("Audit record was not written to the journal, attempt {}", attempt, failure);
            }

            @Override
            public void failedDelivery(ConsumerRecords<?, ?> records, Exception failure, int attempt) {
                log.warn("Audit batch of {} records was not written to the journal, attempt {}",
                        records.count(), attempt, failure);
            }
        });
        return handler;
    }
}
