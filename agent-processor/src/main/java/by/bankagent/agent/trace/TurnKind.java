package by.bankagent.agent.trace;

public enum TurnKind {
    USER_MESSAGE,
    /** A payment intent changed outside a turn; the trace keeps it as a turn of one step. */
    DIALOG_EVENT
}
