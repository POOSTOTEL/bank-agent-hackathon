package by.bankagent.contracts.audit;

/**
 * Typed body of an audit event; {@link AuditEventType#payloadType()} names the record of each type.
 * A payload never contains an OTP, a token or a key. Accounts and UNPs are written in full: the journal is internal.
 */
public sealed interface AuditPayload
        permits UserMessagePayload, AgentReplyPayload, LlmCallPayload, ToolCallPayload, BankApiCallPayload,
        PaymentEventPayload, ErrorPayload {
}
