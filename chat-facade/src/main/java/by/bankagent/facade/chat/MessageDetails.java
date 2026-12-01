package by.bankagent.facade.chat;

import java.util.List;

import by.bankagent.contracts.agent.AgentReply;
import by.bankagent.contracts.agent.AnswerFact;
import by.bankagent.contracts.agent.TurnStep;
import by.bankagent.contracts.agent.UiAction;
import by.bankagent.contracts.common.Assumption;
import by.bankagent.contracts.common.DataGap;
import org.jspecify.annotations.Nullable;

/**
 * Structured part of an agent message, stored as one JSON document. The facade keeps and returns it
 * as the agent produced it and never interprets its content, which is why it holds the contract types.
 *
 * @param error set when the message reports a failed turn
 */
public record MessageDetails(
        List<AnswerFact> facts,
        List<Assumption> assumptions,
        List<DataGap> gaps,
        List<String> missing,
        @Nullable String clarificationReason,
        List<TurnStep> steps,
        List<UiAction> actions,
        @Nullable MessageError error) {

    public static final MessageDetails NONE =
            new MessageDetails(List.of(), List.of(), List.of(), List.of(), null, List.of(), List.of(), null);

    public MessageDetails {
        facts = List.copyOf(facts);
        assumptions = List.copyOf(assumptions);
        gaps = List.copyOf(gaps);
        missing = List.copyOf(missing);
        steps = List.copyOf(steps);
        actions = List.copyOf(actions);
    }

    public static MessageDetails of(AgentReply reply, @Nullable MessageError error) {
        return new MessageDetails(reply.facts(), reply.assumptions(), reply.gaps(), reply.missing(),
                reply.clarificationReason(), reply.steps(), reply.actions(), error);
    }

    public static MessageDetails failure(MessageError error) {
        return new MessageDetails(List.of(), List.of(), List.of(), List.of(), null, List.of(), List.of(), error);
    }
}
