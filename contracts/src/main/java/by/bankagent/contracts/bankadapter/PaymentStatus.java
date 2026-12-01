package by.bankagent.contracts.bankadapter;

/** Status of a bank payment document; {@code bank-adapter} maps the bank's numeric codes to it. */
public enum PaymentStatus {
    DRAFT,
    READY_TO_SIGN,
    AWAITING_SECOND_SIGNATURE,
    /** Signed and accepted by the bank, not yet debited. */
    ACCEPTED,
    EXECUTED,
    REJECTED,
    /** A status code the adapter does not know; the document is still returned. */
    UNKNOWN
}
