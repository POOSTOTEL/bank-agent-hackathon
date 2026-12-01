package by.bankagent.platform.retry;

import by.bankagent.platform.error.ApiException;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;

/**
 * Repeats an idempotent call that failed transiently. Only {@code bank-adapter} uses it, for calls to
 * the bank: reads, and writes that carry an idempotency key. A ProblemDetail of our own services is
 * never retried, otherwise retries would multiply along the call chain.
 */
public final class TransientRetry {

    private TransientRetry() {
    }

    /**
     * A template that repeats the call while it fails with an {@link ApiException} whose code is
     * retryable, with an exponentially growing pause. {@code RetryTemplate#invoke} rethrows the last
     * exception once the attempts are used up.
     */
    public static RetryTemplate template(RetrySettings settings) {
        RetryPolicy policy = RetryPolicy.builder()
                .maxRetries(settings.maxAttempts() - 1L)
                .delay(settings.initialDelay())
                .multiplier(settings.multiplier())
                .maxDelay(settings.maxDelay())
                .predicate(TransientRetry::isTransient)
                .build();
        return new RetryTemplate(policy);
    }

    /** True for a failure that may not repeat: the bank is unavailable or timed out. */
    public static boolean isTransient(Throwable failure) {
        return failure instanceof ApiException exception && exception.errorCode().retryable();
    }
}
