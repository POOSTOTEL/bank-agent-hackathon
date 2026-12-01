package by.bankagent.retrieval.counterparty;

import java.util.Set;

import by.bankagent.contracts.retrieval.MatchMethod;
import org.jspecify.annotations.Nullable;

/**
 * A counterparty, that is all index entries with one UNP, and what every search stage says about it.
 *
 * @param name             the name of the entry that matched the query best
 * @param nameSimilarity   {@link NameSimilarity} of the query and the name
 * @param vectorSimilarity cosine similarity of the embeddings; 0 when the vector stage did not find it
 * @param rerankScore      relevance from the reranker; null when the counterparty was not reranked
 */
record ScoredCounterparty(
        String unp,
        String name,
        double nameSimilarity,
        double vectorSimilarity,
        @Nullable Double rerankScore,
        Set<MatchMethod> foundBy) {

    ScoredCounterparty {
        foundBy = Set.copyOf(foundBy);
    }

    /**
     * The better of the name similarity and the reranker's relevance. Cosine similarity of embeddings
     * is not a part of the score: it is not calibrated and only brings candidates to the reranker.
     */
    double score() {
        return rerankScore == null ? nameSimilarity : Math.max(nameSimilarity, rerankScore);
    }

    /** The order in which counterparties are sent to the reranker, before its scores are known. */
    double preliminaryScore() {
        return Math.max(nameSimilarity, vectorSimilarity);
    }
}
