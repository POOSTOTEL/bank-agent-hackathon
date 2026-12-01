package by.bankagent.facade.support;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import by.bankagent.contracts.audit.AuditEvent;
import by.bankagent.contracts.audit.AuditEventType;
import by.bankagent.platform.audit.AuditTransport;

/** Keeps the published audit events instead of sending them to Kafka. */
public final class RecordingAuditTransport implements AuditTransport {

    private final List<AuditEvent> events = new CopyOnWriteArrayList<>();

    @Override
    public void send(AuditEvent event) {
        events.add(event);
    }

    public List<AuditEvent> eventsOf(String chatId, AuditEventType type) {
        return events.stream()
                .filter(event -> chatId.equals(event.chatId()) && event.type() == type)
                .toList();
    }

    public void clear() {
        events.clear();
    }
}
