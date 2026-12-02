package by.bankagent.payment.intent.infra;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import by.bankagent.contracts.bankadapter.PaymentRecipient;
import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.payment.PaymentIntentCloseReason;
import by.bankagent.contracts.payment.PaymentIntentStatus;
import by.bankagent.contracts.payment.PaymentRequisites;
import by.bankagent.contracts.payment.PaymentWarning;
import by.bankagent.contracts.payment.RequisiteSource;
import by.bankagent.payment.intent.Intent;
import by.bankagent.payment.intent.IntentRecord;
import by.bankagent.payment.intent.PreparationTurn;
import by.bankagent.payment.intent.PreparedInTurn;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Storage of payment intents and of the journal of their status changes. */
@Repository
public class IntentRepository {

    private static final String SELECT_INTENT = """
            SELECT id, client_id, chat_id, status, close_reason, amount, currency, purpose, payer_account,
                   recipient_name, recipient_unp, recipient_account, recipient_bank_name, recipient_bank_bic,
                   requisites_hash, requisite_sources, warnings, document_id, document_status, bank_reference,
                   otp_attempts_left, signature_claimed_at, created_at, expires_at, closed_at
              FROM payment_intent
            """;

    private static final TypeReference<List<RequisiteSource>> REQUISITE_SOURCES = new TypeReference<>() {
    };
    private static final TypeReference<List<PaymentWarning>> WARNINGS = new TypeReference<>() {
    };

    private final JdbcClient jdbc;
    private final JsonMapper json;

    IntentRepository(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public Optional<Intent> find(UUID id) {
        return jdbc.sql(SELECT_INTENT + " WHERE id = :id")
                .param("id", id)
                .query(this::toRecord)
                .optional()
                .map(IntentRecord::intent);
    }

    /** Reads the intent and locks its row until the end of the current transaction. */
    public Optional<IntentRecord> lock(UUID id) {
        return jdbc.sql(SELECT_INTENT + " WHERE id = :id FOR UPDATE")
                .param("id", id)
                .query(this::toRecord)
                .optional();
    }

    /** The intent of the chat that awaits confirmation, if there is one. */
    public Optional<IntentRecord> findAwaitingConfirmation(long clientId, String chatId) {
        return jdbc.sql(SELECT_INTENT + " WHERE client_id = :clientId AND chat_id = :chatId AND status = :status")
                .param("clientId", clientId)
                .param("chatId", chatId)
                .param("status", PaymentIntentStatus.AWAITING_CONFIRMATION.name())
                .query(this::toRecord)
                .optional();
    }

    /** Same as {@link #findAwaitingConfirmation}, with the row locked until the end of the current transaction. */
    public Optional<IntentRecord> lockAwaitingConfirmation(long clientId, String chatId) {
        return jdbc.sql(SELECT_INTENT + """
                         WHERE client_id = :clientId AND chat_id = :chatId AND status = :status
                           FOR UPDATE
                        """)
                .param("clientId", clientId)
                .param("chatId", chatId)
                .param("status", PaymentIntentStatus.AWAITING_CONFIRMATION.name())
                .query(this::toRecord)
                .optional();
    }

    /** The intent a dialog turn has prepared, with the fingerprint of the request that prepared it. */
    public Optional<PreparedInTurn> findPreparedInTurn(long clientId, String turnId) {
        return jdbc.sql("SELECT * FROM payment_intent WHERE client_id = :clientId AND turn_id = :turnId")
                .param("clientId", clientId)
                .param("turnId", turnId)
                .query((row, rowNumber) -> new PreparedInTurn(
                        toRecord(row, rowNumber).intent(), row.getString("request_fingerprint")))
                .optional();
    }

    /** Intents of a client, newest first. */
    public List<Intent> findByClient(
            long clientId, @Nullable String chatId, @Nullable PaymentIntentStatus status, int limit) {
        StringBuilder sql = new StringBuilder(SELECT_INTENT).append(" WHERE client_id = :clientId");
        if (chatId != null) {
            sql.append(" AND chat_id = :chatId");
        }
        if (status != null) {
            sql.append(" AND status = :status");
        }
        sql.append(" ORDER BY created_at DESC, id LIMIT :limit");
        JdbcClient.StatementSpec statement = jdbc.sql(sql.toString())
                .param("clientId", clientId)
                .param("limit", limit);
        if (chatId != null) {
            statement = statement.param("chatId", chatId);
        }
        if (status != null) {
            statement = statement.param("status", status.name());
        }
        return statement.query(this::toRecord).list().stream().map(IntentRecord::intent).toList();
    }

    /** Ids of intents still awaiting confirmation past their deadline, oldest deadline first. */
    public List<UUID> findOverdue(Instant now, int limit) {
        return jdbc.sql("""
                        SELECT id
                          FROM payment_intent
                         WHERE status = :status AND expires_at <= :now
                         ORDER BY expires_at
                         LIMIT :limit
                        """)
                .param("status", PaymentIntentStatus.AWAITING_CONFIRMATION.name())
                .param("now", Timestamp.from(now))
                .param("limit", limit)
                .query(UUID.class)
                .list();
    }

    /**
     * @param turn the dialog turn the intent is prepared in; null for an intent prepared outside a turn
     * @throws org.springframework.dao.DuplicateKeyException when the chat already has an intent awaiting
     *         confirmation, or the turn has already prepared one
     */
    public void insert(Intent intent, @Nullable PreparationTurn turn) {
        PaymentRequisites requisites = intent.requisites();
        PaymentRecipient recipient = requisites.recipient();
        jdbc.sql("""
                        INSERT INTO payment_intent (
                            id, client_id, chat_id, status, close_reason, amount, currency, purpose, payer_account,
                            recipient_name, recipient_unp, recipient_account, recipient_bank_name, recipient_bank_bic,
                            requisites_hash, requisite_sources, warnings, document_id, document_status,
                            bank_reference, otp_attempts_left, created_at, expires_at, closed_at, turn_id,
                            request_fingerprint)
                        VALUES (
                            :id, :clientId, :chatId, :status, :closeReason, :amount, :currency, :purpose, :payerAccount,
                            :recipientName, :recipientUnp, :recipientAccount, :recipientBankName, :recipientBankBic,
                            :requisitesHash, CAST(:requisiteSources AS jsonb), CAST(:warnings AS jsonb), :documentId,
                            :documentStatus, :bankReference, :otpAttemptsLeft, :createdAt, :expiresAt, :closedAt,
                            :turnId, :requestFingerprint)
                        """)
                .param("turnId", turn == null ? null : turn.turnId(), Types.VARCHAR)
                .param("requestFingerprint", turn == null ? null : turn.requestFingerprint(), Types.VARCHAR)
                .param("id", intent.id())
                .param("clientId", intent.clientId())
                .param("chatId", intent.chatId())
                .param("status", intent.status().name())
                .param("closeReason", nameOrNull(intent.closeReason()), Types.VARCHAR)
                .param("amount", requisites.amount().amount())
                .param("currency", requisites.currency())
                .param("purpose", requisites.purpose())
                .param("payerAccount", requisites.payerAccount())
                .param("recipientName", recipient.name())
                .param("recipientUnp", recipient.unp())
                .param("recipientAccount", recipient.account())
                .param("recipientBankName", recipient.bankName())
                .param("recipientBankBic", recipient.bankBic())
                .param("requisitesHash", intent.requisitesHash())
                .param("requisiteSources", json.writeValueAsString(intent.requisiteSources()))
                .param("warnings", json.writeValueAsString(intent.warnings()))
                .param("documentId", intent.documentId())
                .param("documentStatus", intent.documentStatus().name())
                .param("bankReference", intent.bankReference(), Types.VARCHAR)
                .param("otpAttemptsLeft", intent.otpAttemptsLeft())
                .param("createdAt", Timestamp.from(intent.createdAt()))
                .param("expiresAt", Timestamp.from(intent.expiresAt()))
                .param("closedAt", timestampOrNull(intent.closedAt()), Types.TIMESTAMP)
                .update();
    }

    /** Stores the changeable part of the intent. Saving ends a signature attempt, whatever its outcome. */
    public void save(Intent intent) {
        jdbc.sql("""
                        UPDATE payment_intent
                           SET status = :status,
                               close_reason = :closeReason,
                               document_status = :documentStatus,
                               bank_reference = :bankReference,
                               otp_attempts_left = :otpAttemptsLeft,
                               closed_at = :closedAt,
                               signature_claimed_at = NULL
                         WHERE id = :id
                        """)
                .param("id", intent.id())
                .param("status", intent.status().name())
                .param("closeReason", nameOrNull(intent.closeReason()), Types.VARCHAR)
                .param("documentStatus", intent.documentStatus().name())
                .param("bankReference", intent.bankReference(), Types.VARCHAR)
                .param("otpAttemptsLeft", intent.otpAttemptsLeft())
                .param("closedAt", timestampOrNull(intent.closedAt()), Types.TIMESTAMP)
                .update();
    }

    public void claimSignature(UUID id, Instant at) {
        jdbc.sql("UPDATE payment_intent SET signature_claimed_at = :at WHERE id = :id")
                .param("id", id)
                .param("at", Timestamp.from(at))
                .update();
    }

    public void releaseSignatureClaim(UUID id) {
        jdbc.sql("UPDATE payment_intent SET signature_claimed_at = NULL WHERE id = :id")
                .param("id", id)
                .update();
    }

    /**
     * Appends a status change to {@code payment_intent_event}.
     *
     * @param from   null for the creation of the intent
     * @param userId bank user that caused the change; null for a change made by the service itself
     */
    public void recordTransition(@Nullable PaymentIntentStatus from, Intent after, @Nullable Long userId, Instant at) {
        jdbc.sql("""
                        INSERT INTO payment_intent_event (intent_id, from_status, to_status, close_reason, user_id, occurred_at)
                        VALUES (:intentId, :fromStatus, :toStatus, :closeReason, :userId, :occurredAt)
                        """)
                .param("intentId", after.id())
                .param("fromStatus", nameOrNull(from), Types.VARCHAR)
                .param("toStatus", after.status().name())
                .param("closeReason", nameOrNull(after.closeReason()), Types.VARCHAR)
                .param("userId", userId, Types.BIGINT)
                .param("occurredAt", Timestamp.from(at))
                .update();
    }

    private IntentRecord toRecord(ResultSet row, int rowNumber) throws SQLException {
        PaymentRecipient recipient = new PaymentRecipient(
                row.getString("recipient_name"), row.getString("recipient_unp"), row.getString("recipient_account"),
                row.getString("recipient_bank_name"), row.getString("recipient_bank_bic"));
        PaymentRequisites requisites = new PaymentRequisites(
                new Money(row.getBigDecimal("amount")), row.getString("currency"), row.getString("purpose"),
                row.getString("payer_account"), recipient);
        String closeReason = row.getString("close_reason");
        Intent intent = new Intent(
                row.getObject("id", UUID.class),
                row.getLong("client_id"),
                row.getString("chat_id"),
                PaymentIntentStatus.valueOf(row.getString("status")),
                closeReason == null ? null : PaymentIntentCloseReason.valueOf(closeReason),
                requisites,
                row.getString("requisites_hash"),
                json.readValue(row.getString("requisite_sources"), REQUISITE_SOURCES),
                json.readValue(row.getString("warnings"), WARNINGS),
                row.getLong("document_id"),
                PaymentStatus.valueOf(row.getString("document_status")),
                row.getString("bank_reference"),
                row.getInt("otp_attempts_left"),
                row.getTimestamp("created_at").toInstant(),
                row.getTimestamp("expires_at").toInstant(),
                instantOrNull(row.getTimestamp("closed_at")));
        return new IntentRecord(intent, instantOrNull(row.getTimestamp("signature_claimed_at")));
    }

    private static @Nullable String nameOrNull(@Nullable Enum<?> value) {
        return value == null ? null : value.name();
    }

    private static @Nullable Timestamp timestampOrNull(@Nullable Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private static @Nullable Instant instantOrNull(@Nullable Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}
