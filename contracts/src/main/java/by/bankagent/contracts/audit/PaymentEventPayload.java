package by.bankagent.contracts.audit;

import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.contracts.payment.PaymentIntentCloseReason;
import by.bankagent.contracts.payment.PaymentIntentStatus;
import by.bankagent.contracts.payment.PaymentRequisites;
import org.jspecify.annotations.Nullable;

/**
 * Payload of the payment events ({@code PAYMENT_DRAFT_PREPARED}, {@code CONFIRMATION_REQUESTED},
 * {@code PAYMENT_CONFIRMED}, {@code PAYMENT_CANCELLED}, {@code CONFIRMATION_EXPIRED}), published by
 * {@code payment-processor}. Who acted and when are {@code userId} and {@code occurredAt} of the event.
 *
 * @param status        status of the intent after the event
 * @param bankReference reference assigned by the bank; set after a confirmation
 */
public record PaymentEventPayload(
        String intentId,
        long documentId,
        Money amount,
        String currency,
        String recipientName,
        String recipientUnp,
        String recipientAccount,
        String payerAccount,
        String purpose,
        String requisitesHash,
        PaymentIntentStatus status,
        @Nullable PaymentIntentCloseReason closeReason,
        @Nullable String bankReference) implements AuditPayload {

    public static PaymentEventPayload of(PaymentIntent intent) {
        PaymentRequisites requisites = intent.requisites();
        return new PaymentEventPayload(
                intent.intentId(),
                intent.documentId(),
                requisites.amount(),
                requisites.currency(),
                requisites.recipient().name(),
                requisites.recipient().unp(),
                requisites.recipient().account(),
                requisites.payerAccount(),
                requisites.purpose(),
                intent.requisitesHash(),
                intent.status(),
                intent.closeReason(),
                intent.bankReference());
    }
}
