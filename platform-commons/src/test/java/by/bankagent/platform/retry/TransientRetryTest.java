package by.bankagent.platform.retry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.platform.error.ApiException;
import by.bankagent.platform.error.RemoteErrorCode;
import org.junit.jupiter.api.Test;
import org.springframework.core.retry.RetryTemplate;

class TransientRetryTest {

    private static final RetrySettings THREE_QUICK_ATTEMPTS =
            new RetrySettings(3, Duration.ofMillis(1), 2.0, Duration.ofMillis(5));
    /** 100 ms * 3 * 3: what the third pause would be without the upper bound. */
    private static final long UNCAPPED_THIRD_PAUSE_MS = 900;

    @Test
    void repeatsATransientFailureUntilTheCallSucceeds() {
        AtomicInteger calls = new AtomicInteger();
        RetryTemplate template = TransientRetry.template(THREE_QUICK_ATTEMPTS);

        String result = template.invoke(() -> {
            if (calls.incrementAndGet() < 3) {
                throw new ApiException(CommonErrorCode.BANK_UNAVAILABLE);
            }
            return "balance";
        });

        assertThat(result).isEqualTo("balance");
        assertThat(calls).hasValue(3);
    }

    @Test
    void givesUpAfterTheConfiguredAttemptsAndRethrowsTheLastFailure() {
        List<ApiException> failures = new ArrayList<>();
        RetryTemplate template = TransientRetry.template(THREE_QUICK_ATTEMPTS);

        Throwable thrown = catchThrowable(() -> template.invoke(() -> {
            ApiException failure = new ApiException(CommonErrorCode.BANK_TIMEOUT);
            failures.add(failure);
            throw failure;
        }));

        assertThat(failures).hasSize(3);
        assertThat(thrown).isSameAs(failures.get(2));
    }

    @Test
    void doesNotRepeatAFailureThatIsNotRetryable() {
        AtomicInteger calls = new AtomicInteger();
        RetryTemplate template = TransientRetry.template(THREE_QUICK_ATTEMPTS);

        assertThatThrownBy(() -> template.invoke(() -> {
            calls.incrementAndGet();
            throw new ApiException(CommonErrorCode.BANK_REJECTED_REQUEST);
        })).isInstanceOf(ApiException.class);

        assertThat(calls).hasValue(1);
    }

    @Test
    void doesNotRepeatAnExceptionThatIsNotAnApiException() {
        AtomicInteger calls = new AtomicInteger();
        RetryTemplate template = TransientRetry.template(THREE_QUICK_ATTEMPTS);

        assertThatThrownBy(() -> template.invoke(() -> {
            calls.incrementAndGet();
            throw new IllegalStateException("defect");
        })).isInstanceOf(IllegalStateException.class).hasMessage("defect");

        assertThat(calls).hasValue(1);
    }

    @Test
    void makesASingleCallWhenOneAttemptIsConfigured() {
        AtomicInteger calls = new AtomicInteger();
        RetryTemplate template =
                TransientRetry.template(new RetrySettings(1, Duration.ofMillis(1), 1.0, Duration.ofMillis(1)));

        assertThatThrownBy(() -> template.invoke(() -> {
            calls.incrementAndGet();
            throw new ApiException(CommonErrorCode.BANK_UNAVAILABLE);
        })).isInstanceOf(ApiException.class);

        assertThat(calls).hasValue(1);
    }

    @Test
    void growsThePauseExponentiallyUpToTheLimit() {
        RetrySettings settings = new RetrySettings(4, Duration.ofMillis(100), 3.0, Duration.ofMillis(250));
        List<Long> startedAt = new ArrayList<>();
        RetryTemplate template = TransientRetry.template(settings);

        catchThrowable(() -> template.invoke(() -> {
            startedAt.add(System.nanoTime());
            throw new ApiException(CommonErrorCode.BANK_UNAVAILABLE);
        }));

        assertThat(startedAt).hasSize(4);
        assertThat(pauseMillis(startedAt, 1)).isGreaterThanOrEqualTo(100L);
        assertThat(pauseMillis(startedAt, 2)).isGreaterThanOrEqualTo(250L);
        assertThat(pauseMillis(startedAt, 3)).isBetween(250L, UNCAPPED_THIRD_PAUSE_MS - 200L);
    }

    @Test
    void recognisesTransientFailuresByTheRetryableFlagOfTheCode() {
        assertThat(TransientRetry.isTransient(new ApiException(CommonErrorCode.BANK_UNAVAILABLE))).isTrue();
        assertThat(TransientRetry.isTransient(new ApiException(CommonErrorCode.BANK_TIMEOUT))).isTrue();
        assertThat(TransientRetry.isTransient(new ApiException(CommonErrorCode.DOCUMENT_NOT_FOUND))).isFalse();
        assertThat(TransientRetry.isTransient(new ApiException(new RemoteErrorCode("X", 503, true)))).isTrue();
        assertThat(TransientRetry.isTransient(new IllegalStateException("defect"))).isFalse();
    }

    @Test
    void rejectsSettingsThatCannotDescribeARetry() {
        Duration pause = Duration.ofMillis(1);

        assertThatIllegalArgumentException().isThrownBy(() -> new RetrySettings(0, pause, 2.0, pause))
                .withMessageContaining("maxAttempts");
        assertThatIllegalArgumentException().isThrownBy(() -> new RetrySettings(3, pause, 0.99, pause))
                .withMessageContaining("multiplier");
        assertThat(new RetrySettings(1, pause, 1.0, pause).maxAttempts()).isEqualTo(1);
    }

    private static long pauseMillis(List<Long> startedAt, int attemptIndex) {
        return Duration.ofNanos(startedAt.get(attemptIndex) - startedAt.get(attemptIndex - 1)).toMillis();
    }
}
