package by.bankagent.contracts.llm;

/**
 * @param title chat title of 1 to 60 characters
 */
public record ChatTitleResponse(String title, LlmUsage usage) {
}
