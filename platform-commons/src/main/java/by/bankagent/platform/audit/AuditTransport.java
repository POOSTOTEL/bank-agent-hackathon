package by.bankagent.platform.audit;

import by.bankagent.contracts.audit.AuditEvent;

/**
 * Delivers audit events to the journal. The default implementation writes to Kafka; a service test
 * replaces the bean with a recording one to assert on published events.
 */
public interface AuditTransport {

    /** Must return quickly and must not throw because the journal is unavailable. */
    void send(AuditEvent event);
}
