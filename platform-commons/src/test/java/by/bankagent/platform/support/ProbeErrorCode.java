package by.bankagent.platform.support;

import by.bankagent.contracts.common.ErrorCode;

/** Error codes of the test service; their texts are in {@code messages_*.properties} of the test resources. */
public enum ProbeErrorCode implements ErrorCode {
    PROBE_LIMIT_EXCEEDED(409, false),
    /** Has no text in any bundle. */
    PROBE_UNTRANSLATED(422, true);

    private final int httpStatus;
    private final boolean retryable;

    ProbeErrorCode(int httpStatus, boolean retryable) {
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
