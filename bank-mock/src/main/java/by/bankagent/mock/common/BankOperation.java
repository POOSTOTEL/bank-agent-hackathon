package by.bankagent.mock.common;

public enum BankOperation {
    CLIENT_PROFILE,
    ACCOUNT_BALANCE,
    COUNTERPARTIES,
    DOCUMENT_LIST,
    DOCUMENT_CREATE,
    DOCUMENT_FILL,
    DOCUMENT_SIGN;

    public static final String REQUEST_ATTRIBUTE = BankOperation.class.getName();

    public boolean requiresIdempotencyKey() {
        return this == DOCUMENT_CREATE || this == DOCUMENT_SIGN;
    }

    public boolean usesCodedErrors() {
        return this == ACCOUNT_BALANCE;
    }
}
