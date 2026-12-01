package by.bankagent.mock.support;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import by.bankagent.mock.fault.Pause;

/** Remembers requested delays instead of sleeping. */
public final class RecordingPause implements Pause {

    private final List<Duration> pauses = new ArrayList<>();

    @Override
    public void pause(Duration duration) {
        pauses.add(duration);
    }

    public List<Duration> pauses() {
        return List.copyOf(pauses);
    }

    public void reset() {
        pauses.clear();
    }
}
