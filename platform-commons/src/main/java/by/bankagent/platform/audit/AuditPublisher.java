package by.bankagent.platform.audit;

import java.time.Clock;
import java.util.UUID;

import by.bankagent.contracts.audit.AuditEvent;
import by.bankagent.contracts.audit.AuditEventType;
import by.bankagent.contracts.audit.AuditPayload;
import by.bankagent.platform.context.CallContext;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;

/**
 * The only way a service writes to the audit journal. The event is completed with the identifiers of
 * the current call ({@link CallContext}), the trace id, the service name and the time. Publishing
 * never fails the business operation: any failure is logged and the method returns.
 */
public class AuditPublisher {

    private static final Logger log = LoggerFactory.getLogger(AuditPublisher.class);

    private final AuditTransport transport;
    private final Clock clock;
    private final String serviceName;
    private final ObjectProvider<Tracer> tracer;

    public AuditPublisher(AuditTransport transport, Clock clock, String serviceName, ObjectProvider<Tracer> tracer) {
        this.transport = transport;
        this.clock = clock;
        this.serviceName = serviceName;
        this.tracer = tracer;
    }

    /**
     * @param payload the record of {@link AuditEventType#payloadType()}; it must not contain an OTP, a token or a key
     */
    public void publish(AuditEventType type, AuditPayload payload) {
        try {
            transport.send(new AuditEvent(
                    UUID.randomUUID().toString(),
                    clock.instant(),
                    serviceName,
                    type,
                    CallContext.clientId().orElse(null),
                    CallContext.userId().orElse(null),
                    CallContext.chatId().orElse(null),
                    CallContext.turnId().orElse(null),
                    currentTraceId(),
                    payload));
        } catch (RuntimeException failure) {
            log.error("Audit event {} was not published", type, failure);
        }
    }

    private @Nullable String currentTraceId() {
        Tracer available = tracer.getIfAvailable();
        Span span = available == null ? null : available.currentSpan();
        return span == null ? null : span.context().traceId();
    }
}
