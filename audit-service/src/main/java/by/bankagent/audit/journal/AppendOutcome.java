package by.bankagent.audit.journal;

import java.util.List;

import by.bankagent.contracts.audit.AuditEvent;

/**
 * @param stored     events added to the journal
 * @param duplicates events that were already there: a redelivery
 * @param refused    events the journal will never accept, the same instances as passed to the journal
 */
public record AppendOutcome(int stored, int duplicates, List<RefusedEvent> refused) {

    public AppendOutcome {
        refused = List.copyOf(refused);
    }

    public record RefusedEvent(AuditEvent event, Reason reason) {
    }

    public enum Reason {
        /** Older than the accepted age or later than the next month: no partition is kept for such a date. */
        OUTSIDE_ACCEPTED_PERIOD,
        /** The database cannot hold the content, for example a NUL character in a text. */
        NOT_STORABLE
    }
}
