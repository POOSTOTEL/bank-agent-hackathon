package by.bankagent.audit.journal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import by.bankagent.audit.JournalStand;
import by.bankagent.audit.SampleEvents;
import by.bankagent.audit.journal.AppendOutcome.Reason;
import by.bankagent.audit.journal.AppendOutcome.RefusedEvent;
import by.bankagent.contracts.audit.AuditEvent;
import by.bankagent.contracts.audit.AuditEventType;
import by.bankagent.contracts.audit.MessageChannel;
import by.bankagent.contracts.audit.UserMessagePayload;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

class AuditJournalTest extends JournalStand {

    private static final Duration MAX_EVENT_AGE = Duration.ofDays(31);
    private static final Instant MICROSECOND_BEFORE_FEBRUARY = Instant.parse("2027-01-31T23:59:59.999999Z");
    private static final Instant FEBRUARY = Instant.parse("2027-02-01T00:00:00Z");

    @Autowired
    private AuditJournal journal;

    @Autowired
    private JdbcClient jdbc;

    @ParameterizedTest
    @EnumSource(AuditEventType.class)
    void returnsTheStoredEventOfEveryTypeUnchanged(AuditEventType type) {
        AuditEvent event = SampleEvents.event().type(type).client(SampleEvents.newClientId())
                .chat(SampleEvents.newId("chat")).turn(SampleEvents.newId("turn")).trace(SampleEvents.newId("trace"))
                .build();

        AppendOutcome outcome = journal.append(List.of(event));

        assertThat(outcome).isEqualTo(new AppendOutcome(1, 0, List.of()));
        assertThat(journal.find(event.eventId())).contains(event);
    }

    @Test
    void storesAnEventWithoutClientUserChatTurnAndTrace() {
        AuditEvent event = SampleEvents.event().type(AuditEventType.BANK_API_CALL).user(null).build();

        journal.append(List.of(event));

        assertThat(journal.find(event.eventId())).contains(event);
    }

    @Test
    void findsNothingByAnUnknownId() {
        assertThat(journal.find(SampleEvents.newId("missing"))).isEmpty();
    }

    @Test
    void skipsAnEventThatIsAlreadyInTheJournal() {
        long clientId = SampleEvents.newClientId();
        AuditEvent event = SampleEvents.event().client(clientId).build();
        AuditEvent another = SampleEvents.event().client(clientId).build();
        journal.append(List.of(event));

        AppendOutcome redelivery = journal.append(List.of(event, another));

        assertThat(redelivery).isEqualTo(new AppendOutcome(1, 1, List.of()));
        assertThat(eventsOf(clientId)).containsExactlyInAnyOrder(event, another);
    }

    @Test
    void storesOnceAnEventRepeatedInsideOneBatch() {
        long clientId = SampleEvents.newClientId();
        AuditEvent event = SampleEvents.event().client(clientId).build();

        AppendOutcome outcome = journal.append(List.of(event, event));

        assertThat(outcome).isEqualTo(new AppendOutcome(1, 1, List.of()));
        assertThat(eventsOf(clientId)).containsExactly(event);
    }

    @Test
    void keepsTimeToTheMicrosecondAndRecognizesTheRedeliveryOfAFinerValue() {
        AuditEvent event = SampleEvents.event().at(Instant.parse("2026-12-10T08:00:00.123456789Z")).build();
        journal.append(List.of(event));

        AppendOutcome redelivery = journal.append(List.of(event));

        assertThat(redelivery).isEqualTo(new AppendOutcome(0, 1, List.of()));
        assertThat(journal.find(event.eventId()).orElseThrow().occurredAt())
                .isEqualTo(Instant.parse("2026-12-10T08:00:00.123456Z"));
    }

    @Test
    void acceptsAnEventOfExactlyTheMaximumAgeAndRefusesAnOlderOne() {
        AuditEvent oldest = SampleEvents.event().at(NOW.minus(MAX_EVENT_AGE)).build();
        AuditEvent tooOld = SampleEvents.event().at(NOW.minus(MAX_EVENT_AGE).minusNanos(1_000)).build();

        AppendOutcome outcome = journal.append(List.of(oldest, tooOld));

        assertThat(outcome).isEqualTo(new AppendOutcome(
                1, 0, List.of(new RefusedEvent(tooOld, Reason.OUTSIDE_ACCEPTED_PERIOD))));
        assertThat(journal.find(oldest.eventId())).contains(oldest);
        assertThat(journal.find(tooOld.eventId())).isEmpty();
    }

    @Test
    void acceptsAnEventUntilTheEndOfTheNextMonthAndRefusesALaterOne() {
        AuditEvent latest = SampleEvents.event().at(MICROSECOND_BEFORE_FEBRUARY).build();
        AuditEvent tooLate = SampleEvents.event().at(FEBRUARY).build();

        AppendOutcome outcome = journal.append(List.of(tooLate, latest));

        assertThat(outcome).isEqualTo(new AppendOutcome(
                1, 0, List.of(new RefusedEvent(tooLate, Reason.OUTSIDE_ACCEPTED_PERIOD))));
        assertThat(journal.find(latest.eventId())).contains(latest);
        assertThat(journal.find(tooLate.eventId())).isEmpty();
    }

    @Test
    void refusesEveryEventOfABatchThatLiesOutsideTheAcceptedPeriod() {
        AuditEvent tooLate = SampleEvents.event().at(FEBRUARY).build();

        AppendOutcome outcome = journal.append(List.of(tooLate));

        assertThat(outcome).isEqualTo(new AppendOutcome(
                0, 0, List.of(new RefusedEvent(tooLate, Reason.OUTSIDE_ACCEPTED_PERIOD))));
    }

    @Test
    void createsThePartitionOfAnEarlierMonthWhenItsEventArrives() {
        AuditEvent november = SampleEvents.event().at(Instant.parse("2026-11-30T23:59:59.999999Z")).build();

        AppendOutcome outcome = journal.append(List.of(november));

        assertThat(outcome.stored()).isEqualTo(1);
        assertThat(partitionOf(november)).isEqualTo("audit_event_2026_11");
    }

    @Test
    void storesTheRestOfABatchWhenTheDatabaseCannotHoldOneEvent() {
        long clientId = SampleEvents.newClientId();
        AuditEvent first = SampleEvents.event().client(clientId).build();
        AuditEvent withNulCharacter = SampleEvents.event().client(clientId)
                .payload(new UserMessagePayload("m-1", "text\u0000with NUL", MessageChannel.TEXT)).build();
        AuditEvent last = SampleEvents.event().client(clientId).build();
        journal.append(List.of(first));

        AppendOutcome outcome = journal.append(List.of(first, withNulCharacter, last));

        assertThat(outcome).isEqualTo(new AppendOutcome(
                1, 1, List.of(new RefusedEvent(withNulCharacter, Reason.NOT_STORABLE))));
        assertThat(eventsOf(clientId)).containsExactlyInAnyOrder(first, last);
    }

    @Test
    void anEmptyBatchChangesNothing() {
        assertThat(journal.append(List.of())).isEqualTo(new AppendOutcome(0, 0, List.of()));
    }

    private List<AuditEvent> eventsOf(long clientId) {
        return journal.page(new EventQuery(clientId, null, null, null, null, null, null, null, 200)).items();
    }

    private String partitionOf(AuditEvent event) {
        return jdbc.sql("SELECT CAST(CAST(tableoid AS regclass) AS text) FROM audit_event WHERE event_id = :eventId")
                .param("eventId", event.eventId())
                .query(String.class)
                .single();
    }
}
