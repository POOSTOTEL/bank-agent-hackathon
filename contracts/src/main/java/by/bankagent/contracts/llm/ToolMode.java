package by.bankagent.contracts.llm;

public enum ToolMode {
    /** The provider's own tool calling. */
    NATIVE,
    /** A JSON protocol in the message text, for models without tool calling. */
    JSON
}
