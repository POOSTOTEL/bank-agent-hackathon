package by.bankagent.payment.intent;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.contracts.payment.PaymentErrorCode;
import by.bankagent.contracts.payment.PaymentIntentStatus;
import by.bankagent.payment.intent.infra.IntentRepository;
import by.bankagent.platform.error.ApiException;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

/** Reading, cancelling and expiring intents. An overdue intent is never shown as still awaiting confirmation. */
@Service
public class PaymentIntents {

    private final IntentRepository repository;
    private final IntentTransitions transitions;
    private final IntentProperties properties;
    private final IntentClock clock;

    PaymentIntents(
            IntentRepository repository, IntentTransitions transitions, IntentProperties properties,
            IntentClock clock) {
        this.repository = repository;
        this.transitions = transitions;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * @param clientId client the caller acts for
     * @throws ApiException {@code INTENT_NOT_FOUND}, or {@code ACCESS_DENIED} when the intent is another client's
     */
    public Intent current(UUID intentId, long clientId) {
        Intent intent = repository.find(intentId)
                .orElseThrow(() -> new ApiException(PaymentErrorCode.INTENT_NOT_FOUND));
        if (intent.clientId() != clientId) {
            throw new ApiException(CommonErrorCode.ACCESS_DENIED);
        }
        return expiredIfOverdue(intent, clock.now());
    }

    /** Intents of the client, newest first, optionally of one chat and in one status. */
    public List<Intent> list(long clientId, @Nullable String chatId, @Nullable PaymentIntentStatus status) {
        Instant now = clock.now();
        return repository.findByClient(clientId, chatId, status, properties.listLimit()).stream()
                .map(intent -> expiredIfOverdue(intent, now))
                .filter(intent -> status == null || intent.status() == status)
                .toList();
    }

    public Intent cancel(UUID intentId, long clientId) {
        current(intentId, clientId);
        return transitions.cancelByUser(intentId);
    }

    /**
     * Closes intents whose confirmation deadline has passed.
     *
     * @return how many intents this call expired
     */
    public int expireOverdueIntents() {
        List<UUID> overdue = repository.findOverdue(clock.now(), properties.expiryBatchSize());
        return (int) overdue.stream()
                .map(transitions::expireIfOverdue)
                .filter(intent -> intent.status() == PaymentIntentStatus.EXPIRED)
                .count();
    }

    private Intent expiredIfOverdue(Intent intent, Instant now) {
        return intent.isOverdue(now) ? transitions.expireIfOverdue(intent.id()) : intent;
    }
}
