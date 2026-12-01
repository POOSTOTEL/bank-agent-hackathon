package by.bankagent.payment;

import by.bankagent.contracts.common.ErrorCode;

/** Error codes of this service that are absent from the shared {@code PaymentErrorCode}. */
public enum PaymentProcessorErrorCode implements ErrorCode {
    /** Another confirmation of the same intent is being signed in the bank right now. */
    CONFIRMATION_IN_PROGRESS(409, true),
    /** The client has no account a payment could be debited from. */
    CLIENT_HAS_NO_ACCOUNTS(422, false);

    private final int httpStatus;
    private final boolean retryable;

    PaymentProcessorErrorCode(int httpStatus, boolean retryable) {
        this.httpStatus = httpStatus;
        this.retryable = retryable;
    }

    @Override
    public String code() {
        return name();
    }

    @Override
    public int httpStatus() {
        return httpStatus;
    }

    @Override
    public boolean retryable() {
        return retryable;
    }
}
