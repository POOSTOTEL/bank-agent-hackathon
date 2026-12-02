package by.bankagent.facade;

import by.bankagent.contracts.common.ErrorCode;

/** Error codes raised by the facade itself; texts are in {@code messages_*.properties}. */
public enum FacadeErrorCode implements ErrorCode {

    AUDIO_TOO_LARGE(413, false),
    CLIENT_BUSY(409, false),
    SESSION_LIMIT_REACHED(503, true);

    private final int httpStatus;
    private final boolean retryable;

    FacadeErrorCode(int httpStatus, boolean retryable) {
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
