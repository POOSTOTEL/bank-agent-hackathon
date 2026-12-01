package by.bankagent.contracts.audit;

import org.jspecify.annotations.Nullable;

/**
 * Payload of {@code ERROR}: a failure that stopped an operation.
 *
 * @param code      error code, for example {@code BANK_UNAVAILABLE}
 * @param message   text of the error in the language of the request
 * @param operation what was being done, for example a tool name or {@code turn}
 */
public record ErrorPayload(String code, String message, int httpStatus, boolean retryable, @Nullable String operation)
        implements AuditPayload {
}
