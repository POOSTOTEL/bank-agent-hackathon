package by.bankagent.agent.trace;

public enum ReferenceKind {
    COUNTERPARTY,
    PAYMENT,
    /** A choice between bank-provided options that {@code prepare_payment} asked for. */
    PAYMENT_CHOICE,
    PAYMENT_INTENT
}
