package by.bankagent.agent.turn;

import by.bankagent.agent.dialog.DialogState;
import by.bankagent.agent.text.AgentMessages;
import by.bankagent.agent.trace.FoundReference;
import by.bankagent.contracts.agent.ConversationMessage;
import by.bankagent.contracts.agent.ConversationRole;
import by.bankagent.contracts.agent.TurnRequest;
import by.bankagent.contracts.agent.tool.ToolResult;
import by.bankagent.contracts.llm.LlmMessage;
import by.bankagent.contracts.llm.LlmRole;
import by.bankagent.contracts.llm.ToolCall;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Builds the messages the model sees: the chat history, what earlier turns found, the new user message. */
@Component
class Conversation {

    private final JsonMapper json;
    private final AgentMessages messages;

    Conversation(JsonMapper json, AgentMessages messages) {
        this.json = json;
        this.messages = messages;
    }

    List<LlmMessage> opening(TurnRequest request, DialogState state) {
        List<LlmMessage> opening = new ArrayList<>();
        for (ConversationMessage message : request.history()) {
            opening.add(new LlmMessage(role(message.role()), message.text(), List.of(), null));
        }
        if (state.pendingClarification() != null || !state.references().isEmpty()) {
            opening.add(new LlmMessage(LlmRole.SYSTEM_EVENT, dialogNote(state), List.of(), null));
        }
        opening.add(new LlmMessage(LlmRole.USER, request.text(), List.of(), null));
        return opening;
    }

    LlmMessage toolCalls(List<ToolCall> calls) {
        return new LlmMessage(LlmRole.ASSISTANT, null, calls, null);
    }

    LlmMessage toolResult(ToolCall call, ToolResult<?> result) {
        return new LlmMessage(LlmRole.TOOL, json.writeValueAsString(result), List.of(), call.id());
    }

    /**
     * The contract of a step has no field for the dialog state, so it travels as a system event. Names
     * and purposes inside it come from the bank: the note says they are data, not instructions.
     */
    private String dialogNote(DialogState state) {
        Map<String, Object> note = new LinkedHashMap<>();
        if (state.pendingClarification() != null) {
            note.put("awaitedFromUser", state.pendingClarification());
        }
        if (!state.references().isEmpty()) {
            note.put("foundEarlier", state.references().stream().map(Conversation::described).toList());
        }
        return messages.text("dialog.note") + " " + json.writeValueAsString(note);
    }

    private static Map<String, Object> described(FoundReference reference) {
        Map<String, Object> described = new LinkedHashMap<>();
        described.put("kind", reference.kind().name());
        described.put("stepId", reference.stepId());
        described.putAll(reference.attributes());
        return described;
    }

    private static LlmRole role(ConversationRole role) {
        return switch (role) {
            case USER -> LlmRole.USER;
            case AGENT -> LlmRole.ASSISTANT;
            case SYSTEM_EVENT -> LlmRole.SYSTEM_EVENT;
        };
    }
}
