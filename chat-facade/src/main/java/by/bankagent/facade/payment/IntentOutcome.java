package by.bankagent.facade.payment;

import java.util.Optional;

import by.bankagent.contracts.agent.DialogEventType;
import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.contracts.payment.PaymentIntentCloseReason;
import org.jspecify.annotations.Nullable;

/** What the state of a payment intent means for the dialog. */
final class IntentOutcome {

    /** Where the facade looked at the intent. */
    enum Seen {
        /** The UI read the intent for the payment card or has just confirmed it. */
        ON_CARD_REQUEST,
        /** The user has just cancelled the intent with the button of the payment card. */
        ON_CARD_CANCEL,
        /** The facade checked the intents of the chat before a new turn. */
        BEFORE_TURN
    }

    private IntentOutcome() {
    }

    static boolean isFinal(PaymentIntent intent) {
        return switch (intent.status()) {
            case AWAITING_CONFIRMATION -> false;
            case CONFIRMED, CANCELLED, EXPIRED, FAILED -> true;
        };
    }

    /**
     * The event the agent has to be told about. Empty when the intent is still waiting, and for a
     * cancellation the facade did not make: then the agent cancelled the intent itself and knows it.
     */
    static Optional<DialogEventType> eventOf(PaymentIntent intent, Seen seen) {
        return switch (intent.status()) {
            case AWAITING_CONFIRMATION -> Optional.empty();
            case CONFIRMED -> Optional.of(DialogEventType.PAYMENT_CONFIRMED);
            case EXPIRED -> Optional.of(DialogEventType.CONFIRMATION_EXPIRED);
            case FAILED -> Optional.of(DialogEventType.CONFIRMATION_FAILED);
            case CANCELLED -> cancellationEvent(intent.closeReason(), seen);
        };
    }

    private static Optional<DialogEventType> cancellationEvent(@Nullable PaymentIntentCloseReason reason, Seen seen) {
        if (reason == PaymentIntentCloseReason.SUPERSEDED) {
            return Optional.of(DialogEventType.PAYMENT_SUPERSEDED);
        }
        return seen == Seen.ON_CARD_CANCEL ? Optional.of(DialogEventType.PAYMENT_CANCELLED) : Optional.empty();
    }
}
