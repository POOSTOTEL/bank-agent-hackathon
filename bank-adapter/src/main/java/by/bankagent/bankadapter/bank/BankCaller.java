package by.bankagent.bankadapter.bank;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import by.bankagent.bankadapter.BankAdapterProperties;
import by.bankagent.contracts.audit.AuditEventType;
import by.bankagent.contracts.audit.BankApiCallPayload;
import by.bankagent.contracts.common.BankOperation;
import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.platform.audit.AuditPublisher;
import by.bankagent.platform.error.ApiException;
import by.bankagent.platform.retry.RetrySettings;
import by.bankagent.platform.retry.TransientRetry;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

/**
 * Runs one bank method: repeats it while the bank is unavailable, turns every failure into an
 * {@link ApiException} with a common code and writes a {@code BANK_API_CALL} audit event per attempt.
 */
@Component
class BankCaller {

    private static final Logger log = LoggerFactory.getLogger(BankCaller.class);

    private final RetryTemplate retry;
    private final AuditPublisher audit;

    BankCaller(BankAdapterProperties properties, AuditPublisher audit) {
        BankAdapterProperties.Retry settings = properties.retry();
        this.retry = TransientRetry.template(new RetrySettings(
                settings.maxAttempts(), settings.initialDelay(), settings.multiplier(), settings.maxDelay()));
        this.audit = audit;
    }

    /**
     * @param call a single HTTP exchange; it is invoked again for every repeated attempt
     * @throws ApiException with a {@link CommonErrorCode} once the bank refused or the attempts are used up
     */
    <T> T execute(BankOperation operation, Supplier<ResponseEntity<T>> call) {
        AtomicInteger attempts = new AtomicInteger();
        return retry.invoke(() -> attempt(operation, attempts.incrementAndGet(), call));
    }

    private <T> T attempt(BankOperation operation, int attempt, Supplier<ResponseEntity<T>> call) {
        // A monotonic clock: the wall clock may jump while the call is in flight.
        long startedAt = System.nanoTime();
        try {
            ResponseEntity<T> response = call.get();
            T body = response.getBody();
            if (body == null) {
                throw new RestClientException("Bank answered " + response.getStatusCode() + " without a body");
            }
            publishCall(operation, response.getStatusCode().value(), startedAt, attempt, null);
            return body;
        } catch (BankErrorResponse errorResponse) {
            ApiException failure = BankErrorTranslator.translate(operation, errorResponse);
            log.warn("Bank refused {} on attempt {} with HTTP {} (bank code {}, message '{}'), mapped to {}",
                    operation, attempt, errorResponse.status(), errorResponse.bankCode(),
                    errorResponse.bankMessage(), failure.errorCode().code());
            publishCall(operation, errorResponse.status(), startedAt, attempt, failure);
            throw failure;
        } catch (ApiException noResponse) {
            log.warn("Bank did not answer {} on attempt {}: {}", operation, attempt, noResponse.errorCode().code());
            publishCall(operation, null, startedAt, attempt, noResponse);
            throw noResponse;
        } catch (RestClientException unreadable) {
            ApiException failure = new ApiException(CommonErrorCode.BANK_UNAVAILABLE, unreadable);
            log.warn("Bank answer to {} on attempt {} could not be read", operation, attempt, unreadable);
            publishCall(operation, null, startedAt, attempt, failure);
            throw failure;
        }
    }

    private void publishCall(
            BankOperation operation, @Nullable Integer httpStatus, long startedAt, int attempt,
            @Nullable ApiException failure) {
        long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
        String errorCode = failure == null ? null : failure.errorCode().code();
        audit.publish(AuditEventType.BANK_API_CALL,
                BankApiCallPayload.of(operation, httpStatus, durationMs, attempt, errorCode));
    }
}
