package by.bankagent.contracts.agent;

public enum StepType {
    /** Glossary hints found in the user's text. */
    TEXT_NORMALIZATION,
    TOOL_CALL,
    FINAL_ANSWER,
    CLARIFICATION,
    /** A dialog event recorded in the trace: confirmation, cancellation, expiry, replacement. */
    DIALOG_EVENT
}
