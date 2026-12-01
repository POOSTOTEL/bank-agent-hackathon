package by.bankagent.contracts.agent;

import by.bankagent.contracts.payment.PaymentIntent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Reports a change of a payment intent to the dialog so that the agent can refer to it later.
 *
 * @param paymentIntent the intent in its new state, as returned by {@code payment-processor}
 */
public record DialogEventRequest(
        @NotNull Long clientId,
        @NotBlank String chatId,
        @NotNull DialogEventType type,
        @NotNull PaymentIntent paymentIntent) {
}
