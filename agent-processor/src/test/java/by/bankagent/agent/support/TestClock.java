package by.bankagent.agent.support;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

/** A clock that stands still unless a test tells it to jump forward on every reading. */
public final class TestClock extends Clock {

    public static final Instant START = Instant.parse("2026-12-01T09:00:00Z");

    private Instant now = START;
    private Duration stepPerReading = Duration.ZERO;

    public synchronized void reset() {
        now = START;
        stepPerReading = Duration.ZERO;
    }

    /** Every later reading returns a moment this much after the previous one. */
    public synchronized void advanceOnEveryReading(Duration step) {
        stepPerReading = step;
    }

    public synchronized void advance(Duration duration) {
        now = now.plus(duration);
    }

    @Override
    public synchronized Instant instant() {
        Instant reading = now;
        now = now.plus(stepPerReading);
        return reading;
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public synchronized Clock withZone(ZoneId zone) {
        return Clock.fixed(now, zone);
    }
}
