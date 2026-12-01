package by.bankagent.contracts.llm;

/**
 * @param profile       model profile that served the step
 * @param model         model name at the provider
 * @param promptVersion version of the system prompt file, for example {@code agent_system_v1}
 * @param latencyMs     time spent on the provider calls of this step, repairs included
 */
public record LlmUsage(
        String profile,
        String model,
        String promptVersion,
        int promptTokens,
        int completionTokens,
        long latencyMs) {
}
