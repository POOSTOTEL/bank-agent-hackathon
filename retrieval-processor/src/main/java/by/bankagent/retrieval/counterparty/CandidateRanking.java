package by.bankagent.retrieval.counterparty;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * Splits the found counterparties into matches and look-alikes.
 *
 * @param candidates  counterparties that match the query, best first
 * @param similar     look-alikes below the match threshold; filled only when nothing matched
 * @param closeScores the two best matches are too close in score to choose between them
 */
record CandidateRanking(List<ScoredCounterparty> candidates, List<ScoredCounterparty> similar, boolean closeScores) {

    private static final Comparator<ScoredCounterparty> BEST_FIRST = Comparator
            .comparingDouble(ScoredCounterparty::score)
            .thenComparingDouble(ScoredCounterparty::vectorSimilarity)
            .reversed()
            .thenComparing(ScoredCounterparty::name)
            .thenComparing(ScoredCounterparty::unp);

    static CandidateRanking of(Collection<ScoredCounterparty> found, ResolveProperties settings, int limit) {
        List<ScoredCounterparty> matches = found.stream()
                .filter(counterparty -> counterparty.score() >= settings.matchThreshold())
                .sorted(BEST_FIRST)
                .toList();
        if (matches.isEmpty()) {
            return new CandidateRanking(List.of(), lookAlikes(found, settings, limit), false);
        }
        boolean closeScores = matches.size() > 1
                && matches.get(0).score() - matches.get(1).score() <= settings.ambiguityGap();
        return new CandidateRanking(matches.stream().limit(limit).toList(), List.of(), closeScores);
    }

    private static List<ScoredCounterparty> lookAlikes(
            Collection<ScoredCounterparty> found, ResolveProperties settings, int limit) {
        return found.stream()
                .filter(counterparty -> counterparty.score() >= settings.similarThreshold()
                        || counterparty.vectorSimilarity() >= settings.vectorSimilarThreshold())
                .sorted(BEST_FIRST)
                .limit(limit)
                .toList();
    }
}
