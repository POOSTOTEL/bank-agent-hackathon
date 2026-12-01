package by.bankagent.audit.journal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import by.bankagent.audit.JournalStand;
import by.bankagent.audit.SampleEvents;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;

/** Every test works in months of its own, far from the fixed time of the service. */
class JournalPartitionsTest extends JournalStand {

    @Autowired
    private PartitionStore store;

    @Autowired
    private JournalProperties properties;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void theServiceCreatesThePartitionsOfTheCurrentAndTheNextMonthAfterStartup() {
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(existingOf("audit_event_2026_12", "audit_event_2027_01", "audit_event_2027_02"))
                        .containsExactly("audit_event_2026_12", "audit_event_2027_01"));
    }

    @Test
    void theScheduleCreatesPartitionsRightAfterStartupAndThenAtTheConfiguredInterval() {
        ScheduledTaskRegistrar registrar = new ScheduledTaskRegistrar();

        new JournalScheduleConfiguration(partitionsAt("2030-10-20T00:00:00Z"), properties).configureTasks(registrar);

        assertThat(registrar.getFixedDelayTaskList()).singleElement().satisfies(task -> {
            assertThat(task.getInitialDelayDuration()).isZero();
            assertThat(task.getIntervalDuration()).isEqualTo(Duration.ofHours(6));
        });
        registrar.getFixedDelayTaskList().getFirst().getRunnable().run();
        assertThat(existingOf("audit_event_2030_10", "audit_event_2030_11"))
                .containsExactly("audit_event_2030_10", "audit_event_2030_11");
    }

    @Test
    void atTheLastInstantOfAMonthCreatesItsPartitionAndTheNextOneOnly() {
        partitionsAt("2028-01-31T23:59:59.999999Z").createCurrentAndNext();

        assertThat(existingOf(
                "audit_event_2027_12", "audit_event_2028_01", "audit_event_2028_02", "audit_event_2028_03"))
                .containsExactly("audit_event_2028_01", "audit_event_2028_02");
    }

    @Test
    void atTheFirstInstantOfAMonthAddsThePartitionOfTheFollowingMonth() {
        partitionsAt("2028-05-31T23:59:59.999999Z").createCurrentAndNext();

        partitionsAt("2028-06-01T00:00:00Z").createCurrentAndNext();

        assertThat(existingOf(
                "audit_event_2028_05", "audit_event_2028_06", "audit_event_2028_07", "audit_event_2028_08"))
                .containsExactly("audit_event_2028_05", "audit_event_2028_06", "audit_event_2028_07");
    }

    @Test
    void inDecemberCreatesJanuaryOfTheNextYear() {
        partitionsAt("2028-12-15T10:00:00Z").createCurrentAndNext();

        assertThat(existingOf("audit_event_2028_12", "audit_event_2029_01"))
                .containsExactly("audit_event_2028_12", "audit_event_2029_01");
    }

    @Test
    void eventsOnBothSidesOfTheMonthBoundaryLandInTheirOwnPartitions() {
        partitionsAt("2029-03-31T23:59:59.999999Z").createCurrentAndNext();

        String lastOfMarch = insertRow("2029-03-31T23:59:59.999999Z");
        String firstOfApril = insertRow("2029-04-01T00:00:00Z");
        String lastOfApril = insertRow("2029-04-30T23:59:59.999999Z");

        assertThat(partitionOf(lastOfMarch)).isEqualTo("audit_event_2029_03");
        assertThat(partitionOf(firstOfApril)).isEqualTo("audit_event_2029_04");
        assertThat(partitionOf(lastOfApril)).isEqualTo("audit_event_2029_04");
        assertThatThrownBy(() -> insertRow("2029-05-01T00:00:00Z")).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insertRow("2029-02-28T23:59:59.999999Z")).isInstanceOf(DataAccessException.class);
    }

    @Test
    void aRepeatedRunAndARunOfAnotherInstanceKeepExistingPartitionsWithTheirEvents() {
        partitionsAt("2029-08-10T00:00:00Z").createCurrentAndNext();
        String eventId = insertRow("2029-08-10T00:00:00Z");
        JournalPartitions sameInstance = partitionsAt("2029-08-11T00:00:00Z");

        sameInstance.createCurrentAndNext();
        sameInstance.createCurrentAndNext();
        partitionsAt("2029-08-12T00:00:00Z").createCurrentAndNext();

        assertThat(partitionOf(eventId)).isEqualTo("audit_event_2029_08");
    }

    @Test
    void instancesStartingAtTheSameMomentCreateThePartitionOnce() {
        List<CompletableFuture<Void>> instances = List.of(
                CompletableFuture.runAsync(partitionsAt("2030-02-01T00:00:00Z")::createCurrentAndNext),
                CompletableFuture.runAsync(partitionsAt("2030-02-01T00:00:00Z")::createCurrentAndNext),
                CompletableFuture.runAsync(partitionsAt("2030-02-01T00:00:00Z")::createCurrentAndNext));

        assertThat(CompletableFuture.allOf(instances.toArray(CompletableFuture[]::new)))
                .succeedsWithin(1, TimeUnit.MINUTES);
        assertThat(existingOf("audit_event_2030_02", "audit_event_2030_03"))
                .containsExactly("audit_event_2030_02", "audit_event_2030_03");
    }

    @Test
    void aNewPartitionRejectsTruncation() {
        partitionsAt("2030-06-15T00:00:00Z").createCurrentAndNext();

        assertThatThrownBy(() -> jdbc.sql("TRUNCATE audit_event_2030_07").update())
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("audit_event is append-only");
    }

    /** A separate instance of the service whose clock shows the given time. */
    private JournalPartitions partitionsAt(String now) {
        return new JournalPartitions(store, Clock.fixed(Instant.parse(now), ZoneOffset.UTC));
    }

    private List<String> existingOf(String... candidates) {
        return jdbc.sql("""
                SELECT partition.relname
                FROM pg_inherits
                JOIN pg_class parent ON parent.oid = inhparent
                JOIN pg_class partition ON partition.oid = inhrelid
                WHERE parent.relname = 'audit_event' AND partition.relname IN (:candidates)
                ORDER BY partition.relname
                """).param("candidates", List.of(candidates)).query(String.class).list();
    }

    private String insertRow(String occurredAt) {
        String eventId = SampleEvents.newId("boundary");
        jdbc.sql("""
                INSERT INTO audit_event (event_id, occurred_at, service, type, payload)
                VALUES (:eventId, :occurredAt, 'test', 'ERROR', CAST('{}' AS jsonb))
                """).param("eventId", eventId).param("occurredAt", OffsetDateTime.parse(occurredAt)).update();
        return eventId;
    }

    private String partitionOf(String eventId) {
        return jdbc.sql("SELECT CAST(CAST(tableoid AS regclass) AS text) FROM audit_event WHERE event_id = :eventId")
                .param("eventId", eventId)
                .query(String.class)
                .single();
    }
}
