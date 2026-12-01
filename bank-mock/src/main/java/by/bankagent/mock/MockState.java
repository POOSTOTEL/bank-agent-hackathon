package by.bankagent.mock;

import java.util.List;

import by.bankagent.mock.common.Resettable;
import org.springframework.stereotype.Component;

/** Returns everything the mock has changed since start-up to the seed data. */
@Component
public class MockState {

    private final List<Resettable> parts;

    public MockState(List<Resettable> parts) {
        this.parts = parts;
    }

    public void reset() {
        parts.forEach(Resettable::reset);
    }
}
