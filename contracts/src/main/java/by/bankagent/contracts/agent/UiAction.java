package by.bankagent.contracts.agent;

import by.bankagent.contracts.payment.PaymentIntent;

/**
 * Something the UI has to do after showing the answer. Built by code from tool results, never from the model's text.
 *
 * @param paymentIntent the intent to show, to confirm or to update, as returned by {@code payment-processor}
 */
public record UiAction(UiActionType type, PaymentIntent paymentIntent) {
}
