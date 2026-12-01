package by.bankagent.platform.retry;

import java.time.Duration;

/**
 * @param maxAttempts  total number of calls, the first one included
 * @param initialDelay pause before the second attempt
 * @param multiplier   factor applied to the pause after every attempt
 * @param maxDelay     upper bound of a pause
 */
public record RetrySettings(int maxAttempts, Duration initialDelay, double multiplier, Duration maxDelay) {

    public RetrySettings {
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("maxAttempts must be at least 1, got " + maxAttempts);
        }
        if (multiplier < 1) {
            throw new IllegalArgumentException("multiplier must be at least 1, got " + multiplier);
        }
    }
}
