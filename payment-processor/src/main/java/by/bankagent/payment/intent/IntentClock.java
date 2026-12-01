package by.bankagent.payment.intent;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.springframework.stereotype.Component;

/** Current time at the precision the database keeps, so a stored moment reads back equal to the one returned. */
@Component
class IntentClock {

    private final Clock clock;

    IntentClock(Clock clock) {
        this.clock = clock;
    }

    Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MILLIS);
    }
}
