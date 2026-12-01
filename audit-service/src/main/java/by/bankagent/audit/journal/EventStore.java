package by.bankagent.audit.journal;

import java.util.List;
import java.util.Optional;

import by.bankagent.contracts.audit.AuditEvent;

public interface EventStore {

    /** Adds the events that are not in the journal yet; the partitions of their months must exist. */
    InsertResult insert(List<AuditEvent> events);

    /**
     * @param limit how many events to return at most; may exceed {@link EventQuery#limit()} to look past the page
     * @return matching events, newest first
     */
    List<AuditEvent> find(EventQuery query, int limit);

    Optional<AuditEvent> findById(String eventId);

    /**
     * @param inserted    events added by this call; the rest of the storable ones were already in the journal
     * @param notStorable events the database refuses whatever the number of attempts, the same instances as passed in
     */
    record InsertResult(int inserted, List<AuditEvent> notStorable) {

        public InsertResult {
            notStorable = List.copyOf(notStorable);
        }
    }
}
