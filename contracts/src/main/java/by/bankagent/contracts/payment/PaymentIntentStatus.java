package by.bankagent.contracts.payment;

/** {@code AWAITING_CONFIRMATION} is the only non-final state. */
public enum PaymentIntentStatus {
    AWAITING_CONFIRMATION,
    CONFIRMED,
    CANCELLED,
    EXPIRED,
    FAILED
}
