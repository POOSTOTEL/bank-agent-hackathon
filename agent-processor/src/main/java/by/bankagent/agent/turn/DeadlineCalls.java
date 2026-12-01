package by.bankagent.agent.turn;

import by.bankagent.platform.context.CallContextTaskDecorator;
import by.bankagent.platform.error.ApiException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.stereotype.Component;

/**
 * Runs one call of a turn on its own virtual thread and stops waiting for it at the deadline of the turn.
 * The read timeouts of the neighbours are longer than what is left of a turn near its end, and the
 * facade gives up on the agent soon after the turn limit, so a started call must not outlive the turn.
 */
@Component
class DeadlineCalls {

    private final SimpleAsyncTaskExecutor executor = new SimpleAsyncTaskExecutor("turn-call-");
    private final Clock clock;

    DeadlineCalls(Clock clock) {
        this.clock = clock;
        executor.setVirtualThreads(true);
        executor.setTaskDecorator(new CallContextTaskDecorator());
    }

    /**
     * @throws TurnTimedOut when the deadline passes first; the call is interrupted and its result is lost
     */
    <T> T before(Instant deadline, Supplier<T> call) {
        Duration left = Duration.between(clock.instant(), deadline);
        if (!left.isPositive()) {
            throw new TurnTimedOut();
        }
        // The language is fixed as a value: the call may outlive the request whose locale it would read.
        Locale language = LocaleContextHolder.getLocale();
        Future<T> result = executor.submit(() -> {
            LocaleContextHolder.setLocale(language);
            return call.get();
        });
        try {
            return result.get(left.toNanos(), TimeUnit.NANOSECONDS);
        } catch (TimeoutException timeout) {
            result.cancel(true);
            throw new TurnTimedOut();
        } catch (ExecutionException failure) {
            throw unwrapped(failure);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            result.cancel(true);
            throw new IllegalStateException("Turn interrupted while waiting for a call", interrupted);
        }
    }

    private static RuntimeException unwrapped(ExecutionException failure) {
        Throwable cause = failure.getCause();
        if (cause instanceof RuntimeException runtime) {
            return runtime;
        }
        if (cause instanceof Error error) {
            throw error;
        }
        return new IllegalStateException(cause);
    }

    /** The deadline of the turn passed before the call finished. Not an {@link ApiException}: no caller may treat it as a failed call. */
    static final class TurnTimedOut extends RuntimeException {

        private TurnTimedOut() {
            super(TurnLimit.TIME_LIMIT_REACHED.code(), null, false, false);
        }
    }
}
