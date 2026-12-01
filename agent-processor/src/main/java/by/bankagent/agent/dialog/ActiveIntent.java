package by.bankagent.agent.dialog;

import by.bankagent.agent.trace.FoundReference;
import by.bankagent.agent.trace.ReferenceKind;
import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.contracts.payment.PaymentIntentStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** The payment intent of the chat that awaits the user's confirmation. */
public record ActiveIntent(String intentId, Instant expiresAt) {

    static Optional<ActiveIntent> of(PaymentIntent intent) {
        return intent.status() == PaymentIntentStatus.AWAITING_CONFIRMATION
                ? Optional.of(new ActiveIntent(intent.intentId(), intent.expiresAt()))
                : Optional.empty();
    }

    /** The intent the trace last saw awaiting confirmation; empty when its latest record is a final status. */
    static Optional<ActiveIntent> latestIn(List<FoundReference> oldestFirst) {
        return oldestFirst.reversed().stream()
                .filter(reference -> reference.kind() == ReferenceKind.PAYMENT_INTENT)
                .findFirst()
                .filter(reference -> PaymentIntentStatus.AWAITING_CONFIRMATION.name()
                        .equals(reference.attributes().get(FoundReference.INTENT_STATUS)))
                .map(reference -> new ActiveIntent(
                        String.valueOf(reference.attributes().get(FoundReference.INTENT_ID)),
                        Instant.parse(String.valueOf(reference.attributes().get(FoundReference.INTENT_EXPIRES_AT)))));
    }

    boolean awaitsAt(Instant moment) {
        return expiresAt.isAfter(moment);
    }
}
