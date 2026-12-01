package by.bankagent.audit.journal;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import by.bankagent.audit.journal.AppendOutcome.Reason;
import by.bankagent.audit.journal.AppendOutcome.RefusedEvent;
import by.bankagent.audit.journal.EventStore.InsertResult;
import by.bankagent.contracts.audit.AuditEvent;
import by.bankagent.contracts.audit.AuditEventPage;
import org.springframework.stereotype.Service;

/** The journal of operations: events are only added and read, never changed. */
@Service
public class AuditJournal {

    private final EventStore store;
    private final JournalPartitions partitions;
    private final JournalProperties properties;
    private final Clock clock;

    public AuditJournal(EventStore store, JournalPartitions partitions, JournalProperties properties, Clock clock) {
        this.store = store;
        this.partitions = partitions;
        this.properties = properties;
        this.clock = clock;
    }

    /** Adds the events; an event that is already in the journal is skipped, so the call may be repeated. */
    public AppendOutcome append(List<AuditEvent> events) {
        Instant now = clock.instant();
        List<AuditEvent> accepted = new ArrayList<>(events.size());
        List<RefusedEvent> refused = new ArrayList<>();
        for (AuditEvent event : events) {
            if (isInAcceptedPeriod(event.occurredAt(), now)) {
                accepted.add(event);
            } else {
                refused.add(new RefusedEvent(event, Reason.OUTSIDE_ACCEPTED_PERIOD));
            }
        }
        if (accepted.isEmpty()) {
            return new AppendOutcome(0, 0, refused);
        }
        partitions.ensure(monthsOf(accepted));
        InsertResult result = store.insert(accepted);
        result.notStorable().forEach(event -> refused.add(new RefusedEvent(event, Reason.NOT_STORABLE)));
        int duplicates = accepted.size() - result.inserted() - result.notStorable().size();
        return new AppendOutcome(result.inserted(), duplicates, refused);
    }

    /** A page of events, newest first. */
    public AuditEventPage page(EventQuery query) {
        List<AuditEvent> found = store.find(query, query.limit() + 1);
        if (found.size() <= query.limit()) {
            return new AuditEventPage(found, null);
        }
        List<AuditEvent> items = found.subList(0, query.limit());
        return new AuditEventPage(items, EventCursor.after(items.getLast()).encode());
    }

    public Optional<AuditEvent> find(String eventId) {
        return store.findById(eventId);
    }

    /** The upper bound is the end of the next month: the last partition that is created in advance. */
    private boolean isInAcceptedPeriod(Instant occurredAt, Instant now) {
        Instant oldest = now.minus(properties.maxEventAge());
        Instant end = MonthPartition.of(now).next().to();
        return !occurredAt.isBefore(oldest) && occurredAt.isBefore(end);
    }

    private static Set<MonthPartition> monthsOf(List<AuditEvent> events) {
        return events.stream().map(event -> MonthPartition.of(event.occurredAt())).collect(Collectors.toSet());
    }
}
