package by.bankagent.contracts.agent;

public enum ConversationRole {
    USER,
    AGENT,
    /** A message produced by a dialog event: confirmation, cancellation, expiry. */
    SYSTEM_EVENT
}
