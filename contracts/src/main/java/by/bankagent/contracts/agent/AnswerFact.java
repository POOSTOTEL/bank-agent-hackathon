package by.bankagent.contracts.agent;

import java.util.List;

import by.bankagent.contracts.common.SourceRef;

/**
 * A fact of the agent's answer. It always points to an existing step of this or an earlier turn;
 * a statement of the model without such a step is returned among the assumptions instead.
 *
 * @param stepId  {@link TurnStep#stepId()} of the step the fact is taken from
 * @param sources sources of that step's data
 */
public record AnswerFact(String text, String stepId, List<SourceRef> sources) {

    public AnswerFact {
        sources = List.copyOf(sources);
    }
}
