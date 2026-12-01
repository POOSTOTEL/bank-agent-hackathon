package by.bankagent.audit;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import by.bankagent.contracts.agent.StepStatus;
import by.bankagent.contracts.agent.TurnStatus;
import by.bankagent.contracts.agent.UiActionType;
import by.bankagent.contracts.audit.AgentReplyPayload;
import by.bankagent.contracts.audit.AuditEvent;
import by.bankagent.contracts.audit.AuditEventType;
import by.bankagent.contracts.audit.AuditPayload;
import by.bankagent.contracts.audit.BankApiCallPayload;
import by.bankagent.contracts.audit.ErrorPayload;
import by.bankagent.contracts.audit.LlmCallOutcome;
import by.bankagent.contracts.audit.LlmCallPayload;
import by.bankagent.contracts.audit.MessageChannel;
import by.bankagent.contracts.audit.PaymentEventPayload;
import by.bankagent.contracts.audit.ToolCallPayload;
import by.bankagent.contracts.audit.UserMessagePayload;
import by.bankagent.contracts.common.BankOperation;
import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.common.SourceRef;
import by.bankagent.contracts.payment.PaymentIntentCloseReason;
import by.bankagent.contracts.payment.PaymentIntentStatus;
import org.jspecify.annotations.Nullable;

/** Audit events for tests: one payload of every type and identifiers no other test uses. */
public final class SampleEvents {

    public static final long USER_ID = 30700047L;
    public static final String AMOUNT = "1250.50";
    public static final String RECIPIENT_NAME = "ООО Альфа";

    private static final AtomicLong CLIENT_IDS = new AtomicLong(2_000_100_000L);

    private SampleEvents() {
    }

    public static long newClientId() {
        return CLIENT_IDS.incrementAndGet();
    }

    public static String newId(String prefix) {
        return prefix + "-" + UUID.randomUUID();
    }

    public static Builder event() {
        return new Builder();
    }

    public static AuditPayload payload(AuditEventType type) {
        return switch (type) {
            case USER_MESSAGE -> new UserMessagePayload("m-1", "Переведи денег", MessageChannel.VOICE);
            case AGENT_REPLY -> new AgentReplyPayload("m-2", TurnStatus.COMPLETED, "Черновик платежа подготовлен.",
                    2, 1, 0, 3, List.of(UiActionType.SHOW_PAYMENT_CONFIRMATION), "default", null);
            case LLM_CALL -> new LlmCallPayload("default", "deepseek", "agent_system_v1", 1200, 80, 950L,
                    LlmCallOutcome.TOOL_CALLS, List.of("find_payments"), null);
            case TOOL_CALL -> new ToolCallPayload("turn-3:1", "find_payments",
                    Map.of("counterparty", "Альфа", "limit", 1), StepStatus.SUCCEEDED, "Найден 1 платёж",
                    List.of(SourceRef.paymentDocument(20095192L, "IFT0000020095192")), null, 120L);
            case BANK_API_CALL -> BankApiCallPayload.of(BankOperation.DOCUMENT_LIST, 500, 42L, 2, "BANK_UNAVAILABLE");
            case PAYMENT_DRAFT_PREPARED, CONFIRMATION_REQUESTED -> paymentPayload(
                    PaymentIntentStatus.AWAITING_CONFIRMATION, null, null);
            case PAYMENT_CONFIRMED -> paymentPayload(PaymentIntentStatus.CONFIRMED, null, "IFT0000020095400");
            case PAYMENT_CANCELLED -> paymentPayload(
                    PaymentIntentStatus.CANCELLED, PaymentIntentCloseReason.USER_CANCELLED, null);
            case CONFIRMATION_EXPIRED -> paymentPayload(
                    PaymentIntentStatus.EXPIRED, PaymentIntentCloseReason.CONFIRMATION_TIMEOUT, null);
            case ERROR -> new ErrorPayload("BANK_UNAVAILABLE", "Банк временно недоступен.", 502, true, "find_payments");
        };
    }

    private static PaymentEventPayload paymentPayload(
            PaymentIntentStatus status, @Nullable PaymentIntentCloseReason closeReason, @Nullable String bankReference) {
        return new PaymentEventPayload("intent-1", 20095400L, Money.parse(AMOUNT), "BYN", RECIPIENT_NAME, "200000101",
                "BY02BPSB30121962750139330000", "BY23BPSB30121962750139330010", "Оплата по договору № 12",
                "sha256:9f2c", status, closeReason, bankReference);
    }

    public static final class Builder {

        private String eventId = UUID.randomUUID().toString();
        private Instant occurredAt = JournalStand.NOW.minusSeconds(60);
        private AuditEventType type = AuditEventType.USER_MESSAGE;
        private @Nullable AuditPayload payload;
        private @Nullable Long clientId;
        private @Nullable Long userId = USER_ID;
        private @Nullable String chatId;
        private @Nullable String turnId;
        private @Nullable String traceId;

        private Builder() {
        }

        public Builder id(String value) {
            this.eventId = value;
            return this;
        }

        public Builder at(Instant value) {
            this.occurredAt = value;
            return this;
        }

        public Builder type(AuditEventType value) {
            this.type = value;
            return this;
        }

        public Builder payload(AuditPayload value) {
            this.payload = value;
            return this;
        }

        public Builder client(@Nullable Long value) {
            this.clientId = value;
            return this;
        }

        public Builder user(@Nullable Long value) {
            this.userId = value;
            return this;
        }

        public Builder chat(@Nullable String value) {
            this.chatId = value;
            return this;
        }

        public Builder turn(@Nullable String value) {
            this.turnId = value;
            return this;
        }

        public Builder trace(@Nullable String value) {
            this.traceId = value;
            return this;
        }

        public AuditEvent build() {
            return new AuditEvent(eventId, occurredAt, "payment-processor", type, clientId, userId, chatId, turnId,
                    traceId, payload == null ? SampleEvents.payload(type) : payload);
        }
    }
}
