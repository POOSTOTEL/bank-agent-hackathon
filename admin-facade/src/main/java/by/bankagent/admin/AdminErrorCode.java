package by.bankagent.admin;

import by.bankagent.contracts.common.ErrorCode;

/** Error codes raised by the admin facade itself; texts are in {@code messages_*.properties}. */
public enum AdminErrorCode implements ErrorCode {

    TURN_NOT_FOUND(404, false);

    private final int httpStatus;
    private final boolean retryable;

    AdminErrorCode(int httpStatus, boolean retryable) {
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
