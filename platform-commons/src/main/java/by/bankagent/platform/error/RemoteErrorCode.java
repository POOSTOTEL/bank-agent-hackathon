package by.bankagent.platform.error;

import by.bankagent.contracts.common.ErrorCode;

/** An error code as received in the ProblemDetail of another service. */
public record RemoteErrorCode(String code, int httpStatus, boolean retryable) implements ErrorCode {
}
