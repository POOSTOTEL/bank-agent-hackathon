package by.bankagent.agent.tool;

import by.bankagent.contracts.common.ErrorCode;

/**
 * Reasons the agent itself rejects a tool call. They are returned to the model inside the tool result,
 * never as an HTTP response; the status only completes the {@link ErrorCode} contract.
 */
public enum ToolFailureCode implements ErrorCode {
    UNKNOWN_TOOL,
    TOOL_ARGUMENTS_INVALID,
    /** The same tool was already called with the same arguments in this turn. */
    DUPLICATE_TOOL_CALL,
    NO_PENDING_PAYMENT,
    /** The chat has no earlier turn to explain. */
    NO_PREVIOUS_TURN,
    /** The model passed a positive amount that the user wrote only with a minus sign. */
    NEGATIVE_AMOUNT_REQUESTED;

    private static final int UNPROCESSABLE = 422;

    @Override
    public String code() {
        return name();
    }

    @Override
    public int httpStatus() {
        return UNPROCESSABLE;
    }

    @Override
    public boolean retryable() {
        return false;
    }
}
