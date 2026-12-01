package by.bankagent.platform.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import by.bankagent.contracts.audit.AuditEvent;
import by.bankagent.contracts.audit.AuditEventType;
import by.bankagent.contracts.audit.AuditPayload;
import by.bankagent.platform.context.CallContext;
import by.bankagent.platform.support.TestApplication;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

@SpringBootTest(classes = {TestApplication.class, AuditPublisherTest.Journal.class})
class AuditPublisherTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:15:30Z");
    private static final String UUID_PATTERN = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    @Autowired
    private AuditPublisher publisher;

    @Autowired
    private RecordingTransport transport;

    @Autowired
    private Tracer tracer;

    @Autowired
    private ObjectProvider<Tracer> tracerProvider;

    @BeforeEach
    void forgetEarlierEvents() {
        transport.events.clear();
    }

    @AfterEach
    void clearCallContext() {
        MDC.clear();
    }

    @Test
    void completesTheEventWithTheIdentifiersOfTheCurrentCall() {
        CallContext.bindClient(2000000020L, 30700047L);
        CallContext.bindChat("chat-17");
        CallContext.bindTurn("turn-3");
        AuditPayload payload = AuditEvents.payload(AuditEventType.TOOL_CALL);
        Span span = tracer.nextSpan().name("turn").start();

        try (Tracer.SpanInScope ignored = tracer.withSpan(span)) {
            publisher.publish(AuditEventType.TOOL_CALL, payload);
        } finally {
            span.end();
        }

        assertThat(transport.events).hasSize(1);
        AuditEvent event = transport.events.getFirst();
        assertThat(event.eventId()).matches(UUID_PATTERN);
        assertThat(event.occurredAt()).isEqualTo(NOW);
        assertThat(event.service()).isEqualTo("platform-test");
        assertThat(event.type()).isEqualTo(AuditEventType.TOOL_CALL);
        assertThat(event.clientId()).isEqualTo(2000000020L);
        assertThat(event.userId()).isEqualTo(30700047L);
        assertThat(event.chatId()).isEqualTo("chat-17");
        assertThat(event.turnId()).isEqualTo("turn-3");
        assertThat(event.traceId()).isEqualTo(span.context().traceId()).matches("[0-9a-f]{32}");
        assertThat(event.payload()).isSameAs(payload);
    }

    @Test
    void leavesTheIdentifiersEmptyOutsideACall() {
        publisher.publish(AuditEventType.BANK_API_CALL, AuditEvents.payload(AuditEventType.BANK_API_CALL));

        AuditEvent event = transport.events.getFirst();
        assertThat(event.clientId()).isNull();
        assertThat(event.userId()).isNull();
        assertThat(event.chatId()).isNull();
        assertThat(event.turnId()).isNull();
        assertThat(event.traceId()).isNull();
    }

    @Test
    void givesEveryEventItsOwnId() {
        publisher.publish(AuditEventType.ERROR, AuditEvents.payload(AuditEventType.ERROR));
        publisher.publish(AuditEventType.ERROR, AuditEvents.payload(AuditEventType.ERROR));

        assertThat(transport.events).extracting(AuditEvent::eventId).doesNotHaveDuplicates().hasSize(2);
    }

    @Test
    void doesNotFailTheCallerWhenTheTransportFails() {
        AuditPublisher failing = new AuditPublisher(
                event -> {
                    throw new IllegalStateException("journal is down");
                },
                Clock.fixed(NOW, ZoneOffset.UTC), "platform-test", tracerProvider);

        assertThatCode(() -> failing.publish(AuditEventType.ERROR, AuditEvents.payload(AuditEventType.ERROR)))
                .doesNotThrowAnyException();
    }

    @Test
    void doesNotFailTheCallerOnAPayloadOfAnotherEventType() {
        assertThatCode(() -> publisher.publish(AuditEventType.USER_MESSAGE, AuditEvents.payload(AuditEventType.ERROR)))
                .doesNotThrowAnyException();

        assertThat(transport.events).isEmpty();
    }

    static final class RecordingTransport implements AuditTransport {

        private final List<AuditEvent> events = new ArrayList<>();

        @Override
        public void send(AuditEvent event) {
            events.add(event);
        }
    }

    @TestConfiguration
    static class Journal {

        @Bean
        RecordingTransport recordingTransport() {
            return new RecordingTransport();
        }

        @Bean
        Clock fixedClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }
}
