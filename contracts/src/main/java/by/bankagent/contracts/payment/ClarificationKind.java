package by.bankagent.contracts.payment;

public enum ClarificationKind {
    /** The recipient has several accounts in the directory. */
    COUNTERPARTY_ACCOUNT,
    /** The account in the source document differs from the directory. */
    COUNTERPARTY_ACCOUNT_MISMATCH,
    /** The client has several accounts and the source does not name one of them. */
    PAYER_ACCOUNT
}
