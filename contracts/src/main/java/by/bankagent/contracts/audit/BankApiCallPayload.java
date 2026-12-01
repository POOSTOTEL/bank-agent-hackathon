package by.bankagent.contracts.audit;

import by.bankagent.contracts.common.BankOperation;
import org.jspecify.annotations.Nullable;

/**
 * Payload of {@code BANK_API_CALL}, published by {@code bank-adapter} for every attempt.
 *
 * @param httpStatus status returned by the bank; null when no response arrived
 * @param attempt    attempt number, from 1
 * @param errorCode  code the failure was mapped to; null for a successful call
 */
public record BankApiCallPayload(
        BankOperation operation,
        String httpMethod,
        String uriTemplate,
        @Nullable Integer httpStatus,
        long durationMs,
        int attempt,
        @Nullable String errorCode) implements AuditPayload {

    public static BankApiCallPayload of(
            BankOperation operation,
            @Nullable Integer httpStatus,
            long durationMs,
            int attempt,
            @Nullable String errorCode) {
        return new BankApiCallPayload(
                operation, operation.httpMethod(), operation.uriTemplate(), httpStatus, durationMs, attempt, errorCode);
    }
}
