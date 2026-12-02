package by.bankagent.agent.tool;

import java.util.List;

/**
 * Where a tool call happens. The client and the chat come from the turn, never from the model.
 *
 * @param stepId    id of the trace step this call is recorded as
 * @param userTexts what the user wrote in this chat, the current message last: the check of values the model
 *                  says it took from the user
 */
public record ToolCallContext(long clientId, String chatId, String turnId, String stepId, List<String> userTexts) {
}
