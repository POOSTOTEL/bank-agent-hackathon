package by.bankagent.contracts.payment;

/** Why an intent left {@code AWAITING_CONFIRMATION} without being confirmed. */
public enum PaymentIntentCloseReason {
    USER_CANCELLED,
    /** A newer intent was prepared in the same chat. */
    SUPERSEDED,
    CONFIRMATION_TIMEOUT,
    OTP_ATTEMPTS_EXHAUSTED,
    BANK_REJECTED
}
