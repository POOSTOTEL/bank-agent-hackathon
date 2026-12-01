package by.bankagent.contracts.agent;

public enum TurnStatus {
    COMPLETED,
    /** The answer is a question to the user; the next turn continues with the same context. */
    NEEDS_CLARIFICATION,
    /** The step or time limit was reached; the answer says what was and what was not done. */
    INCOMPLETE,
    FAILED
}
