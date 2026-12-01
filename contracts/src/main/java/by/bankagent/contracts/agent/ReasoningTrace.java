package by.bankagent.contracts.agent;

/**
 * Data of {@code get_reasoning_trace}: what the user asked in an earlier turn and how the agent answered,
 * with every step, fact, assumption and gap of that turn.
 */
public record ReasoningTrace(String userText, AgentReply reply) {
}
