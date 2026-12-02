package by.bankagent.agent.tool;

import by.bankagent.contracts.payment.PaymentIntent;
import org.jspecify.annotations.Nullable;

/**
 * What a tool call did to the payment intent of the chat. UI actions and the dialog state are derived
 * from these effects, not from the model's text.
 *
 * @param intent   the intent as returned by {@code payment-processor}. For {@link IntentEffectType#NOTHING_PENDING}
 *                 it is the chat's latest intent when that one has expired, otherwise null
 * @param replaced for {@link IntentEffectType#PREPARED}: the intent that was awaiting confirmation in the chat and
 *                 was cancelled as superseded by the new one, in its state after that; null when nothing was replaced
 */
public record IntentEffect(IntentEffectType type, @Nullable PaymentIntent intent, @Nullable PaymentIntent replaced) {

    public IntentEffect(IntentEffectType type, @Nullable PaymentIntent intent) {
        this(type, intent, null);
    }
}
