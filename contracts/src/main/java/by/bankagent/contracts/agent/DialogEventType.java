package by.bankagent.contracts.agent;

/** What happened to a payment intent outside the agent's turn. One intent produces one event. */
public enum DialogEventType {
    PAYMENT_CONFIRMED,
    PAYMENT_CANCELLED,
    CONFIRMATION_EXPIRED,
    /** The intent was replaced by a newer one prepared in the same chat. */
    PAYMENT_SUPERSEDED,
    /** The intent failed: the OTP attempts ran out or the bank rejected the document. */
    CONFIRMATION_FAILED
}
