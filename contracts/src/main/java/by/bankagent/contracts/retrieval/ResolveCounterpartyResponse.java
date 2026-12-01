package by.bankagent.contracts.retrieval;

import java.util.List;

/**
 * @param candidates matches, best first; empty when nothing matched well enough
 * @param similar    look-alikes below the match threshold, offered when {@code candidates} is empty
 * @param ambiguous  the two best candidates are close in score, or the best one has several accounts
 * @param degraded   {@code llm-service} was unavailable: only trigram search was used
 */
public record ResolveCounterpartyResponse(
        String query,
        List<CounterpartyCandidate> candidates,
        List<CounterpartyCandidate> similar,
        boolean ambiguous,
        boolean degraded) {

    public ResolveCounterpartyResponse {
        candidates = List.copyOf(candidates);
        similar = List.copyOf(similar);
    }
}
