package by.bankagent.contracts.llm;

public enum LlmRole {
    USER,
    ASSISTANT,
    /** Result of a tool call; {@link LlmMessage#toolCallId()} names the call. */
    TOOL,
    /** A fact reported by the system, not by the user: a payment was confirmed, cancelled or expired. */
    SYSTEM_EVENT
}
