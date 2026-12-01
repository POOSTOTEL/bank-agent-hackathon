package by.bankagent.contracts.audit;

public enum AuditEventType {
    USER_MESSAGE(UserMessagePayload.class),
    AGENT_REPLY(AgentReplyPayload.class),
    LLM_CALL(LlmCallPayload.class),
    TOOL_CALL(ToolCallPayload.class),
    BANK_API_CALL(BankApiCallPayload.class),
    PAYMENT_DRAFT_PREPARED(PaymentEventPayload.class),
    CONFIRMATION_REQUESTED(PaymentEventPayload.class),
    PAYMENT_CONFIRMED(PaymentEventPayload.class),
    PAYMENT_CANCELLED(PaymentEventPayload.class),
    CONFIRMATION_EXPIRED(PaymentEventPayload.class),
    ERROR(ErrorPayload.class);

    private final Class<? extends AuditPayload> payloadType;

    AuditEventType(Class<? extends AuditPayload> payloadType) {
        this.payloadType = payloadType;
    }

    /** The record an event of this type carries in {@code payload}. */
    public Class<? extends AuditPayload> payloadType() {
        return payloadType;
    }
}
