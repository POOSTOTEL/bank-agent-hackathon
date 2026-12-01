package by.bankagent.audit.journal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import by.bankagent.audit.JournalStand;
import by.bankagent.audit.SampleEvents;
import by.bankagent.contracts.audit.AuditEvent;
import by.bankagent.contracts.audit.AuditEventType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;

class JournalSchemaTest extends JournalStand {

    private static final String APPEND_ONLY = "audit_event is append-only";
    private static final Instant CONFIRMED_AT = Instant.parse("2026-12-10T09:00:00Z");
    private static final int VIEW_COLUMNS = 21;

    @Autowired
    private AuditJournal journal;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void theDatabaseRejectsAnUpdateOfAnEvent() {
        AuditEvent event = stored(SampleEvents.event());

        assertThatThrownBy(() -> jdbc.sql("UPDATE audit_event SET service = 'forged' WHERE event_id = :eventId")
                .param("eventId", event.eventId()).update())
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining(APPEND_ONLY)
                .hasMessageContaining("UPDATE");
        assertThat(journal.find(event.eventId())).contains(event);
    }

    @Test
    void theDatabaseRejectsADeletionOfAnEvent() {
        AuditEvent event = stored(SampleEvents.event());

        assertThatThrownBy(() -> jdbc.sql("DELETE FROM audit_event WHERE event_id = :eventId")
                .param("eventId", event.eventId()).update())
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining(APPEND_ONLY)
                .hasMessageContaining("DELETE");
        assertThat(journal.find(event.eventId())).contains(event);
    }

    @ParameterizedTest
    @ValueSource(strings = {"audit_event", "audit_event_2026_12"})
    void theDatabaseRejectsATruncationOfTheJournalAndOfItsPartition(String table) {
        AuditEvent event = stored(SampleEvents.event());

        assertThatThrownBy(() -> jdbc.sql("TRUNCATE " + table).update())
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining(APPEND_ONLY)
                .hasMessageContaining("TRUNCATE");
        assertThat(journal.find(event.eventId())).contains(event);
    }

    @Test
    void theDatabaseRejectsAChangeMadeDirectlyInAPartition() {
        AuditEvent event = stored(SampleEvents.event());

        assertThatThrownBy(() -> jdbc.sql("DELETE FROM audit_event_2026_12 WHERE event_id = :eventId")
                .param("eventId", event.eventId()).update())
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining(APPEND_ONLY);
        assertThatThrownBy(() -> jdbc.sql("UPDATE audit_event_2026_12 SET payload = '{}' WHERE event_id = :eventId")
                .param("eventId", event.eventId()).update())
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining(APPEND_ONLY);
        assertThat(journal.find(event.eventId())).contains(event);
    }

    @Test
    void theViewShowsConfirmationsCancellationsAndExpirationsWithAmountRecipientAndUser() {
        long clientId = SampleEvents.newClientId();
        AuditEvent confirmed = stored(SampleEvents.event().client(clientId).chat("chat-17").turn("turn-3")
                .trace("4bf92f3577b34da6a3ce929d0e0e4736").type(AuditEventType.PAYMENT_CONFIRMED).at(CONFIRMED_AT));
        stored(SampleEvents.event().client(clientId).type(AuditEventType.PAYMENT_CANCELLED)
                .at(CONFIRMED_AT.plusSeconds(1)));
        stored(SampleEvents.event().client(clientId).type(AuditEventType.CONFIRMATION_EXPIRED)
                .at(CONFIRMED_AT.plusSeconds(2)));
        stored(SampleEvents.event().client(clientId).type(AuditEventType.PAYMENT_DRAFT_PREPARED));
        stored(SampleEvents.event().client(clientId).type(AuditEventType.CONFIRMATION_REQUESTED));
        stored(SampleEvents.event().client(clientId).type(AuditEventType.USER_MESSAGE));

        List<Map<String, Object>> rows = jdbc.sql(
                "SELECT * FROM v_confirmations WHERE client_id = :clientId ORDER BY occurred_at")
                .param("clientId", clientId).query().listOfRows();

        assertThat(rows).extracting(row -> row.get("type"), row -> row.get("status"), row -> row.get("close_reason"))
                .containsExactly(
                        tuple("PAYMENT_CONFIRMED", "CONFIRMED", null),
                        tuple("PAYMENT_CANCELLED", "CANCELLED", "USER_CANCELLED"),
                        tuple("CONFIRMATION_EXPIRED", "EXPIRED", "CONFIRMATION_TIMEOUT"));
        Map<String, Object> row = rows.getFirst();
        assertThat(row).hasSize(VIEW_COLUMNS)
                .containsEntry("event_id", confirmed.eventId())
                .containsEntry("client_id", clientId)
                .containsEntry("user_id", SampleEvents.USER_ID)
                .containsEntry("chat_id", "chat-17")
                .containsEntry("turn_id", "turn-3")
                .containsEntry("trace_id", "4bf92f3577b34da6a3ce929d0e0e4736")
                .containsEntry("intent_id", "intent-1")
                .containsEntry("document_id", 20095400L)
                .containsEntry("amount", new BigDecimal(SampleEvents.AMOUNT))
                .containsEntry("currency", "BYN")
                .containsEntry("recipient_name", SampleEvents.RECIPIENT_NAME)
                .containsEntry("recipient_unp", "200000101")
                .containsEntry("recipient_account", "BY02BPSB30121962750139330000")
                .containsEntry("payer_account", "BY23BPSB30121962750139330010")
                .containsEntry("purpose", "Оплата по договору № 12")
                .containsEntry("requisites_hash", "sha256:9f2c")
                .containsEntry("bank_reference", "IFT0000020095400");
        assertThat(((Timestamp) row.get("occurred_at")).toInstant()).isEqualTo(CONFIRMED_AT);
    }

    @Test
    void grafanaReaderReadsTheJournalAndTheViewAndCannotWrite() throws SQLException {
        long clientId = SampleEvents.newClientId();
        AuditEvent confirmed = stored(SampleEvents.event().client(clientId).type(AuditEventType.PAYMENT_CONFIRMED));

        try (Connection reader = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), "grafana_reader", GRAFANA_READER_PASSWORD)) {
            assertThat(eventIdOf(reader, "audit.audit_event", clientId)).isEqualTo(confirmed.eventId());
            assertThat(eventIdOf(reader, "audit.audit_event_2026_12", clientId)).isEqualTo(confirmed.eventId());
            assertThat(eventIdOf(reader, "audit.v_confirmations", clientId)).isEqualTo(confirmed.eventId());
            assertThatThrownBy(() -> execute(reader, """
                    INSERT INTO audit.audit_event (event_id, occurred_at, service, type, payload)
                    VALUES ('forged-by-reader', '2026-12-10T09:00:00Z', 'grafana', 'ERROR', '{}')
                    """))
                    .isInstanceOf(SQLException.class)
                    .hasMessageContaining("audit_event");
        }
        assertThat(journal.find("forged-by-reader")).isEmpty();
    }

    @Test
    void searchesByClientAndByChatReadTheirIndexes() {
        long clientId = SampleEvents.newClientId();
        String chatId = SampleEvents.newId("chat");
        fillDecemberWithEventsOfOtherClients();
        stored(SampleEvents.event().client(clientId).chat(chatId));
        jdbc.sql("ANALYZE audit_event").update();

        String byClient = plan("client_id = " + clientId);
        String byChat = plan("chat_id = '" + chatId + "'");

        assertThat(byClient).contains("audit_event_2026_12_client_id_occurred_at_idx").doesNotContain("Seq Scan");
        assertThat(byChat).contains("audit_event_2026_12_chat_id_occurred_at_idx").doesNotContain("Seq Scan");
    }

    /** Enough rows for the planner to prefer an index: a nearly empty table is read as a whole. */
    private void fillDecemberWithEventsOfOtherClients() {
        jdbc.sql("""
                INSERT INTO audit_event (event_id, occurred_at, service, type, client_id, chat_id, payload)
                SELECT 'bulk-' || n, CAST(:start AS timestamptz) + n * interval '1 second', 'bulk', 'TOOL_CALL',
                       3000000000 + n % 200, 'bulk-chat-' || n % 2000, '{}'
                FROM generate_series(1, 40000) AS n
                ON CONFLICT DO NOTHING
                """).param("start", OffsetDateTime.parse("2026-12-01T00:00:00Z")).update();
    }

    /** The statement of the search, limited to one month so that only its partition is planned. */
    private String plan(String filter) {
        List<String> lines = jdbc.sql("""
                EXPLAIN SELECT event_id, occurred_at, service, type, client_id, user_id, chat_id, turn_id, trace_id,
                       CAST(payload AS text) AS payload
                FROM audit_event
                WHERE %s AND occurred_at >= '2026-12-01T00:00:00Z' AND occurred_at < '2027-01-01T00:00:00Z'
                ORDER BY occurred_at DESC, event_id DESC LIMIT 51
                """.formatted(filter)).query(String.class).list();
        return String.join("\n", lines);
    }

    private AuditEvent stored(SampleEvents.Builder builder) {
        AuditEvent event = builder.build();
        assertThat(journal.append(List.of(event)).stored()).isEqualTo(1);
        return event;
    }

    private static String eventIdOf(Connection connection, String relation, long clientId) throws SQLException {
        String sql = "SELECT event_id FROM " + relation + " WHERE client_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, clientId);
            try (ResultSet rows = statement.executeQuery()) {
                assertThat(rows.next()).isTrue();
                String eventId = rows.getString(1);
                assertThat(rows.next()).isFalse();
                return eventId;
            }
        }
    }

    private static void execute(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }
}
