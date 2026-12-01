package by.bankagent.agent.eval;

import by.bankagent.contracts.llm.LlmMessage;
import java.util.List;

/**
 * A reference utterance with the first moves that count as correct.
 *
 * @param history        messages of the chat before the utterance, oldest first
 * @param pendingPayment the scenario assumes a payment awaiting confirmation in the chat
 * @param acceptedMoves  the expected move first, then its alternatives
 */
record ReferenceScenario(
        String id,
        long clientId,
        String utterance,
        List<LlmMessage> history,
        boolean pendingPayment,
        List<ExpectedMove> acceptedMoves) {

    ReferenceScenario {
        history = List.copyOf(history);
        acceptedMoves = List.copyOf(acceptedMoves);
    }
}
