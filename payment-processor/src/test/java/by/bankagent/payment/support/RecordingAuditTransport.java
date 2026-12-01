package by.bankagent.payment.support;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import by.bankagent.contracts.audit.AuditEvent;
import by.bankagent.contracts.audit.AuditEventType;
import by.bankagent.platform.audit.AuditTransport;

/** Keeps published audit events in memory instead of sending them to Kafka. */
public class RecordingAuditTransport implements AuditTransport {

    private final List<AuditEvent> events = new CopyOnWriteArrayList<>();

    @Override
    public void send(AuditEvent event) {
        events.add(event);
    }

    public List<AuditEvent> events() {
        return List.copyOf(events);
    }

    public List<AuditEventType> types() {
        return events.stream().map(AuditEvent::type).toList();
    }

    public void clear() {
        events.clear();
    }
}
