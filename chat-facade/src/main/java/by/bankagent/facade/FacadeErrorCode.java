package by.bankagent.facade;

import by.bankagent.contracts.common.ErrorCode;

/** Error codes raised by the facade itself; texts are in {@code messages_*.properties}. */
public enum FacadeErrorCode implements ErrorCode {

    AUDIO_TOO_LARGE(413);

    private final int httpStatus;

    FacadeErrorCode(int httpStatus) {
        this.httpStatus = httpStatus;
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
        return false;
    }
}
