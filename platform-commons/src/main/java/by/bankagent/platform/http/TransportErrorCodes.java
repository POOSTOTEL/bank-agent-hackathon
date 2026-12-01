package by.bankagent.platform.http;

import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.contracts.common.ErrorCode;

/**
 * Codes a client raises when no HTTP response arrives.
 *
 * @param unavailable connection refused, reset or any other I/O failure
 * @param timeout     the connect or read timeout expired
 */
public record TransportErrorCodes(ErrorCode unavailable, ErrorCode timeout) {

    /** Codes for calls between our own services. */
    public static final TransportErrorCodes DEPENDENCY =
            new TransportErrorCodes(CommonErrorCode.DEPENDENCY_UNAVAILABLE, CommonErrorCode.DEPENDENCY_TIMEOUT);

    /** Codes for calls of {@code bank-adapter} to the bank. */
    public static final TransportErrorCodes BANK =
            new TransportErrorCodes(CommonErrorCode.BANK_UNAVAILABLE, CommonErrorCode.BANK_TIMEOUT);
}
