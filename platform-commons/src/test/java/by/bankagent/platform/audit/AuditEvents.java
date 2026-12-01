package by.bankagent.platform.audit;

import java.time.Instant;
import java.util.List;
import java.util.Map;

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

/** Sample audit events: one payload of every type. */
final class AuditEvents {

    static final Instant OCCURRED_AT = Instant.parse("2026-12-01T10:15:30.123Z");
    static final String CHAT_ID = "chat-17";
    static final long CLIENT_ID = 2000000020L;

    private AuditEvents() {
    }

    static AuditEvent ofType(AuditEventType type) {
        return new AuditEvent("7b0e7a52-3c3d-4f55-9a57-1f2f1c0a9d11", OCCURRED_AT, "payment-processor", type,
                CLIENT_ID, 30700047L, CHAT_ID, "turn-3", "4bf92f3577b34da6a3ce929d0e0e4736", payload(type));
    }

    static AuditEvent outsideChat(String eventId, Long clientId) {
        return new AuditEvent(eventId, OCCURRED_AT, "bank-adapter", AuditEventType.BANK_API_CALL,
                clientId, null, null, null, null, payload(AuditEventType.BANK_API_CALL));
    }

    static AuditPayload payload(AuditEventType type) {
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
            case PAYMENT_DRAFT_PREPARED, CONFIRMATION_REQUESTED, PAYMENT_CONFIRMED -> paymentPayload(
                    PaymentIntentStatus.CONFIRMED, null);
            case PAYMENT_CANCELLED -> paymentPayload(PaymentIntentStatus.CANCELLED, PaymentIntentCloseReason.USER_CANCELLED);
            case CONFIRMATION_EXPIRED -> paymentPayload(
                    PaymentIntentStatus.EXPIRED, PaymentIntentCloseReason.CONFIRMATION_TIMEOUT);
            case ERROR -> new ErrorPayload("BANK_UNAVAILABLE", "Банк временно недоступен.", 502, true, "find_payments");
        };
    }

    private static PaymentEventPayload paymentPayload(PaymentIntentStatus status, PaymentIntentCloseReason closeReason) {
        return new PaymentEventPayload("intent-1", 20095400L, Money.parse("1250.50"), "BYN", "ООО Альфа", "200000101",
                "BY02BPSB30121962750139330000", "BY23BPSB30121962750139330010", "Оплата по договору № 12",
                "sha256:9f2c", status, closeReason, "IFT0000020095400");
    }
}
