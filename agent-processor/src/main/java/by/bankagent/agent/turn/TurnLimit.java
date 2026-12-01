package by.bankagent.agent.turn;

import by.bankagent.contracts.common.ErrorCode;

/**
 * The limits that end a turn before the model gives its final answer. The codes mark the last step of
 * such a turn in the trace; the status only completes the {@link ErrorCode} contract.
 */
enum TurnLimit implements ErrorCode {
    STEP_LIMIT_REACHED,
    TIME_LIMIT_REACHED;

    private static final int GATEWAY_TIMEOUT = 504;

    @Override
    public String code() {
        return name();
    }

    @Override
    public int httpStatus() {
        return GATEWAY_TIMEOUT;
    }

    @Override
    public boolean retryable() {
        return true;
    }
}
