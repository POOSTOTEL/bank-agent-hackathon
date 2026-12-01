package by.bankagent.contracts.agent;

import java.time.Instant;
import java.util.List;

import by.bankagent.contracts.common.Assumption;
import by.bankagent.contracts.common.DataGap;
import org.jspecify.annotations.Nullable;

/**
 * The agent's message for the chat: the result of a turn or of a dialog event.
 *
 * @param text                what the user reads
 * @param facts               statements backed by a step, shown separately from assumptions
 * @param missing             for {@link TurnStatus#NEEDS_CLARIFICATION}: the data the user is asked for
 * @param clarificationReason for {@link TurnStatus#NEEDS_CLARIFICATION}: why that data is needed
 * @param steps               trace of the turn in execution order
 * @param actions             what the UI has to do: show the payment card, open the OTP dialog
 * @param modelProfile        profile the turn ran on; null for a dialog event
 * @param errorCode           for {@link TurnStatus#FAILED}: code of the error that stopped the turn
 */
public record AgentReply(
        String turnId,
        TurnStatus status,
        String text,
        List<AnswerFact> facts,
        List<Assumption> assumptions,
        List<DataGap> gaps,
        List<String> missing,
        @Nullable String clarificationReason,
        List<TurnStep> steps,
        List<UiAction> actions,
        @Nullable String modelProfile,
        @Nullable String errorCode,
        Instant createdAt) {

    public AgentReply {
        facts = List.copyOf(facts);
        assumptions = List.copyOf(assumptions);
        gaps = List.copyOf(gaps);
        missing = List.copyOf(missing);
        steps = List.copyOf(steps);
        actions = List.copyOf(actions);
    }
}
