package by.bankagent.payment.intent;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Background task that closes intents nobody confirmed in time. It only ever moves an intent to {@code EXPIRED}. */
@Component
class IntentExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(IntentExpiryJob.class);

    private static final String FAILURES_METRIC = "payment.intent.expiry.failures";

    private final PaymentIntents intents;
    private final Counter failures;

    IntentExpiryJob(PaymentIntents intents, MeterRegistry meters) {
        this.intents = intents;
        this.failures = Counter.builder(FAILURES_METRIC)
                .description("Runs of the intent expiry task that ended with an error")
                .register(meters);
    }

    @Scheduled(fixedDelayString = "${payment-processor.intent.expiry-poll-interval}")
    void expireOverdueIntents() {
        try {
            int expired = intents.expireOverdueIntents();
            if (expired > 0) {
                log.info("Expired {} overdue intents", expired);
            }
        } catch (Exception failure) {
            failures.increment();
            log.error("Expiry of overdue intents failed; it will be retried on the next run", failure);
        }
    }
}
