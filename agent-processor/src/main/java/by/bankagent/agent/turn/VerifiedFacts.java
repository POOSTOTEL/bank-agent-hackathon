package by.bankagent.agent.turn;

import by.bankagent.contracts.agent.AnswerFact;
import by.bankagent.contracts.common.Assumption;
import java.util.List;

/**
 * The facts of a final answer after the check against the trace.
 *
 * @param facts    statements that point to an existing step
 * @param unbacked statements of the model without such a step, turned into assumptions
 */
record VerifiedFacts(List<AnswerFact> facts, List<Assumption> unbacked) {

    VerifiedFacts {
        facts = List.copyOf(facts);
        unbacked = List.copyOf(unbacked);
    }
}
