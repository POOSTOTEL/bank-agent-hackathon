package by.bankagent.agent.support;

import by.bankagent.contracts.audit.AuditEvent;
import by.bankagent.contracts.audit.AuditEventType;
import by.bankagent.contracts.audit.AuditPayload;
import by.bankagent.platform.audit.AuditTransport;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Keeps published audit events in memory so that tests can assert on them. */
public final class RecordingAuditTransport implements AuditTransport {

    private final List<AuditEvent> events = new CopyOnWriteArrayList<>();

    @Override
    public void send(AuditEvent event) {
        events.add(event);
    }

    public void clear() {
        events.clear();
    }

    public List<AuditEvent> events() {
        return List.copyOf(events);
    }

    public <P extends AuditPayload> List<P> payloads(AuditEventType type, Class<P> payloadType) {
        return events.stream()
                .filter(event -> event.type() == type)
                .map(event -> payloadType.cast(event.payload()))
                .toList();
    }
}
