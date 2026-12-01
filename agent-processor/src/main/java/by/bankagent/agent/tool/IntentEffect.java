package by.bankagent.agent.tool;

import by.bankagent.contracts.payment.PaymentIntent;
import org.jspecify.annotations.Nullable;

/**
 * What a tool call did to the payment intent of the chat. UI actions and the dialog state are derived
 * from these effects, not from the model's text.
 *
 * @param intent the intent as returned by {@code payment-processor}; null for {@link IntentEffectType#NOTHING_PENDING}
 */
public record IntentEffect(IntentEffectType type, @Nullable PaymentIntent intent) {
}
