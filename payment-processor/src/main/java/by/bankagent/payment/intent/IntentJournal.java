package by.bankagent.payment.intent;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

import by.bankagent.contracts.audit.AuditEventType;
import by.bankagent.contracts.audit.AuditPayload;
import by.bankagent.contracts.audit.ErrorPayload;
import by.bankagent.contracts.audit.PaymentEventPayload;
import by.bankagent.contracts.payment.PaymentIntentStatus;
import by.bankagent.payment.intent.infra.IntentRepository;
import by.bankagent.platform.audit.AuditPublisher;
import by.bankagent.platform.context.CallContext;
import by.bankagent.platform.error.ApiException;
import by.bankagent.platform.error.ErrorMessages;
import org.jspecify.annotations.Nullable;
import org.slf4j.MDC;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Records what happens to an intent: every status change goes to {@code payment_intent_event} within the
 * transaction that makes it, and to the audit journal once that transaction has committed.
 */
@Component
class IntentJournal {

    private static final String CONFIRMATION = "confirm_payment_intent";

    private final IntentRepository repository;
    private final AuditPublisher auditPublisher;
    private final ErrorMessages errorMessages;

    IntentJournal(IntentRepository repository, AuditPublisher auditPublisher, ErrorMessages errorMessages) {
        this.repository = repository;
        this.auditPublisher = auditPublisher;
        this.errorMessages = errorMessages;
    }

    void opened(Intent intent) {
        repository.recordTransition(null, intent, CallContext.userId().orElse(null), intent.createdAt());
        PaymentEventPayload payload = PaymentEventPayload.of(intent.toContract());
        afterCommit(intent, List.of(
                new AuditRecord(AuditEventType.PAYMENT_DRAFT_PREPARED, payload),
                new AuditRecord(AuditEventType.CONFIRMATION_REQUESTED, payload)));
    }

    /**
     * @param at when the intent left {@code AWAITING_CONFIRMATION}
     */
    void closed(Intent before, Intent after, Instant at) {
        repository.recordTransition(before.status(), after, CallContext.userId().orElse(null), at);
        PaymentEventPayload payload = PaymentEventPayload.of(after.toContract());
        switch (after.status()) {
            case CONFIRMED -> afterCommit(after, List.of(new AuditRecord(AuditEventType.PAYMENT_CONFIRMED, payload)));
            case CANCELLED -> afterCommit(after, List.of(new AuditRecord(AuditEventType.PAYMENT_CANCELLED, payload)));
            case EXPIRED -> afterCommit(after, List.of(new AuditRecord(AuditEventType.CONFIRMATION_EXPIRED, payload)));
            case FAILED -> {
                // The reason is known to the confirmation that failed: it reports through confirmationFailed().
            }
            case AWAITING_CONFIRMATION ->
                    throw new IllegalStateException("Intent " + after.id() + " is not closed: " + after.status());
        }
    }

    /** Writes the failure that moved the intent to {@code FAILED} to the audit journal. */
    void confirmationFailed(Intent failed, ApiException cause) {
        Locale locale = LocaleContextHolder.getLocale();
        publish(failed, List.of(new AuditRecord(AuditEventType.ERROR, new ErrorPayload(
                cause.errorCode().code(), errorMessages.detail(cause, locale), cause.errorCode().httpStatus(),
                cause.errorCode().retryable(), CONFIRMATION + " " + failed.id()))));
    }

    private void afterCommit(Intent intent, List<AuditRecord> records) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                publish(intent, records);
            }
        });
    }

    /**
     * Publishes on behalf of the intent's client and chat: the expiry task has no request to take them
     * from, and a request may name the client only in its path.
     */
    private void publish(Intent intent, List<AuditRecord> records) {
        String callerClientId = MDC.get(CallContext.CLIENT_ID);
        String callerChatId = MDC.get(CallContext.CHAT_ID);
        MDC.put(CallContext.CLIENT_ID, Long.toString(intent.clientId()));
        MDC.put(CallContext.CHAT_ID, intent.chatId());
        try {
            records.forEach(record -> auditPublisher.publish(record.type(), record.payload()));
        } finally {
            restore(CallContext.CLIENT_ID, callerClientId);
            restore(CallContext.CHAT_ID, callerChatId);
        }
    }

    private static void restore(String key, @Nullable String value) {
        if (value == null) {
            MDC.remove(key);
        } else {
            MDC.put(key, value);
        }
    }

    private record AuditRecord(AuditEventType type, AuditPayload payload) {
    }
}
