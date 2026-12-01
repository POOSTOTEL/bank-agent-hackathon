package by.bankagent.contracts.common;

public enum SourceType {
    CLIENT_PROFILE,
    ACCOUNT_BALANCE,
    COUNTERPARTY_DIRECTORY,
    PAYMENT_DOCUMENT,
    /** The value was stated by the user in the dialog. */
    USER_REQUEST,
    /** The value comes from a service setting, for example a default payment urgency. */
    SERVICE_DEFAULT
}
