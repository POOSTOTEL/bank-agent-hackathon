package by.bankagent.audit.ingest;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import by.bankagent.audit.journal.AppendOutcome;
import by.bankagent.audit.journal.AppendOutcome.RefusedEvent;
import by.bankagent.audit.journal.AuditJournal;
import by.bankagent.contracts.audit.AuditEvent;
import by.bankagent.contracts.audit.AuditServiceApi;
import by.bankagent.platform.audit.AuditEventJson;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.listener.ConsumerRecordRecoverer;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;

/**
 * Writes every batch read from the audit topic to the journal. A record that will never become a
 * journal entry goes to the dead-letter topic and reading goes on. Any other failure (database or
 * broker unavailable) is thrown: the container retries the batch, and offsets are committed only
 * after it has been written, so nothing is lost and a repeated batch creates no duplicates.
 */
@Component
class AuditEventListener {

    private static final Logger log = LoggerFactory.getLogger(AuditEventListener.class);

    private static final String METRIC = "audit.ingest.events";
    private static final String RESULT_TAG = "result";

    private final AuditJournal journal;
    private final ConsumerRecordRecoverer deadLetters;
    private final Counter stored;
    private final Counter duplicates;
    private final Counter deadLettered;

    AuditEventListener(AuditJournal journal, ConsumerRecordRecoverer deadLetters, MeterRegistry meters) {
        this.journal = journal;
        this.deadLetters = deadLetters;
        this.stored = meters.counter(METRIC, RESULT_TAG, "stored");
        this.duplicates = meters.counter(METRIC, RESULT_TAG, "duplicate");
        this.deadLettered = meters.counter(METRIC, RESULT_TAG, "dead_letter");
    }

    @KafkaListener(topics = AuditServiceApi.TOPIC)
    void onRecords(List<ConsumerRecord<String, byte[]>> records) {
        List<AuditEvent> events = new ArrayList<>(records.size());
        Map<AuditEvent, ConsumerRecord<String, byte[]>> sources = new IdentityHashMap<>();
        for (ConsumerRecord<String, byte[]> record : records) {
            try {
                AuditEvent event = read(record);
                events.add(event);
                sources.put(event, record);
            } catch (JacksonException | EventRefusedException unreadable) {
                sendToDeadLetters(record, unreadable);
            }
        }
        AppendOutcome outcome = journal.append(events);
        for (RefusedEvent refused : outcome.refused()) {
            sendToDeadLetters(sources.get(refused.event()),
                    new EventRefusedException("The journal refused the event: " + refused.reason()));
        }
        stored.increment(outcome.stored());
        duplicates.increment(outcome.duplicates());
        log.debug("Audit batch of {} records: {} stored, {} duplicates, {} refused",
                records.size(), outcome.stored(), outcome.duplicates(), outcome.refused().size());
    }

    private static AuditEvent read(ConsumerRecord<String, byte[]> record) {
        byte[] value = record.value();
        AuditEvent event = value == null ? null : AuditEventJson.read(value);
        if (event == null) {
            throw new EventRefusedException("The record has no audit event");
        }
        return event;
    }

    private void sendToDeadLetters(ConsumerRecord<String, byte[]> record, Exception reason) {
        log.warn("Audit record {}-{}@{} goes to the dead-letter topic: {}",
                record.topic(), record.partition(), record.offset(), reason.getMessage());
        deadLetters.accept(record, reason);
        deadLettered.increment();
    }
}
