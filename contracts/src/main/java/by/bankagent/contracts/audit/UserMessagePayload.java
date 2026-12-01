package by.bankagent.contracts.audit;

/** Payload of {@code USER_MESSAGE}, published by {@code chat-facade}. */
public record UserMessagePayload(String messageId, String text, MessageChannel channel) implements AuditPayload {
}
