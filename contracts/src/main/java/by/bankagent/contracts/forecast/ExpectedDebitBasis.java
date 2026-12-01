package by.bankagent.contracts.forecast;

public enum ExpectedDebitBasis {
    /** Continues a detected monthly or weekly rhythm of executed payments. */
    REGULAR_PAYMENT,
    /** A document accepted by the bank and not yet debited. */
    ACCEPTED_DOCUMENT,
    /** Stated by the user in the request. */
    PLANNED_BY_USER
}
