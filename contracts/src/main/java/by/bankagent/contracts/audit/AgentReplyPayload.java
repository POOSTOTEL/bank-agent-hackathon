package by.bankagent.contracts.audit;

import java.util.List;

import by.bankagent.contracts.agent.TurnStatus;
import by.bankagent.contracts.agent.UiActionType;
import org.jspecify.annotations.Nullable;

/**
 * Payload of {@code AGENT_REPLY}, published by {@code chat-facade}.
 *
 * @param errorCode set when the turn failed or the agent could not be reached
 */
public record AgentReplyPayload(
        String messageId,
        TurnStatus status,
        String text,
        int factCount,
        int assumptionCount,
        int gapCount,
        int stepCount,
        List<UiActionType> actions,
        @Nullable String modelProfile,
        @Nullable String errorCode) implements AuditPayload {

    public AgentReplyPayload {
        actions = List.copyOf(actions);
    }
}
