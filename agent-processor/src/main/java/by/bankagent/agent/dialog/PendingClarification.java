package by.bankagent.agent.dialog;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The question the agent asked in its last answer and still waits to be answered.
 *
 * @param missing data the user was asked for
 * @param reason  why that data is needed
 */
public record PendingClarification(List<String> missing, @Nullable String reason) {

    public PendingClarification {
        missing = List.copyOf(missing);
    }
}
