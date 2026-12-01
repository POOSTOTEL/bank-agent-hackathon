package by.bankagent.contracts.llm;

import by.bankagent.contracts.common.ErrorCode;

/** Error codes {@code llm-service} returns in its ProblemDetail responses. */
public enum LlmErrorCode implements ErrorCode {
    /** The model provider did not answer after the allowed retries. */
    LLM_UNAVAILABLE(503, true),
    /** The model answered with invalid JSON or arguments off the schema, and the repair attempt failed too. */
    LLM_INVALID_OUTPUT(502, false),
    MODEL_PROFILE_NOT_FOUND(404, false),
    /** The audio is empty or contains no recognizable speech. */
    SPEECH_NOT_RECOGNIZED(422, false);

    private final int httpStatus;
    private final boolean retryable;

    LlmErrorCode(int httpStatus, boolean retryable) {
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
