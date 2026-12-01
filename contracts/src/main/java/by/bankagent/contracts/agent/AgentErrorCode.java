package by.bankagent.contracts.agent;

import by.bankagent.contracts.common.ErrorCode;

/** Error codes of {@code agent-processor}; texts live in the service's bundles. */
public enum AgentErrorCode implements ErrorCode {
    TURN_NOT_FOUND(404),
    EVAL_RUN_NOT_FOUND(404);

    private final int httpStatus;

    AgentErrorCode(int httpStatus) {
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
