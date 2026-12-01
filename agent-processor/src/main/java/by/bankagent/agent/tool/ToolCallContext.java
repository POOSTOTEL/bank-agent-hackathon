package by.bankagent.agent.tool;

/**
 * Where a tool call happens. The client and the chat come from the turn, never from the model.
 *
 * @param stepId id of the trace step this call is recorded as
 */
public record ToolCallContext(long clientId, String chatId, String turnId, String stepId) {
}
