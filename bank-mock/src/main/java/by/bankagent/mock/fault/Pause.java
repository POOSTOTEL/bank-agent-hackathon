package by.bankagent.mock.fault;

import java.time.Duration;

/** Holds the request for the given time to imitate a slow bank. */
@FunctionalInterface
public interface Pause {

    void pause(Duration duration);
}
