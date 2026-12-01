package by.bankagent.retrieval.counterparty;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;

import by.bankagent.contracts.retrieval.MatchMethod;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class CandidateRankingTest {

    private static final ResolveProperties SETTINGS = new ResolveProperties(5, 30, 10, 0.25, 0.7, 0.4, 0.6, 0.1);
    private static final int LIMIT = 5;

    @Test
    void takesCounterpartyAtMatchThresholdAsCandidate() {
        ScoredCounterparty atThreshold = scored("А", 0.7, 0, null);
        ScoredCounterparty below = scored("Б", 0.69, 0, null);

        CandidateRanking ranking = CandidateRanking.of(List.of(below, atThreshold), SETTINGS, LIMIT);

        assertThat(ranking.candidates()).containsExactly(atThreshold);
        assertThat(ranking.similar()).isEmpty();
        assertThat(ranking.closeScores()).isFalse();
    }

    @Test
    void ordersCandidatesBestFirst() {
        ScoredCounterparty good = scored("А", 0.8, 0, null);
        ScoredCounterparty best = scored("Б", 1.0, 0, null);

        assertThat(CandidateRanking.of(List.of(good, best), SETTINGS, LIMIT).candidates()).containsExactly(best, good);
    }

    @Test
    void breaksTieOfScoresByVectorSimilarityThenByName() {
        ScoredCounterparty second = scored("Б", 0.9, 0.3, null);
        ScoredCounterparty first = scored("В", 0.9, 0.8, null);
        ScoredCounterparty third = scored("Г", 0.9, 0.3, null);

        assertThat(CandidateRanking.of(List.of(third, second, first), SETTINGS, LIMIT).candidates())
                .containsExactly(first, second, third);
    }

    @Test
    void usesRerankScoreWhenItIsHigherThanNameSimilarity() {
        ScoredCounterparty byMeaning = scored("А", 0.1, 0.9, 0.95);
        ScoredCounterparty byName = scored("Б", 0.8, 0.2, 0.3);

        CandidateRanking ranking = CandidateRanking.of(List.of(byName, byMeaning), SETTINGS, LIMIT);

        assertThat(ranking.candidates()).containsExactly(byMeaning, byName);
        assertThat(byMeaning.score()).isEqualTo(0.95);
        assertThat(byName.score()).isEqualTo(0.8);
    }

    @Test
    void reportsCloseScoresWhenGapIsWithinAmbiguityGap() {
        assertThat(ranking(1.0, 0.9).closeScores()).isTrue();
        assertThat(ranking(1.0, 0.925).closeScores()).isTrue();
        assertThat(ranking(1.0, 0.89).closeScores()).isFalse();
    }

    @Test
    void doesNotReportCloseScoresForSingleCandidate() {
        assertThat(CandidateRanking.of(List.of(scored("А", 1.0, 0, null)), SETTINGS, LIMIT).closeScores()).isFalse();
    }

    @Test
    void judgesClosenessBeforeCuttingToLimit() {
        CandidateRanking ranking =
                CandidateRanking.of(List.of(scored("А", 1.0, 0, null), scored("Б", 0.95, 0, null)), SETTINGS, 1);

        assertThat(ranking.candidates()).hasSize(1);
        assertThat(ranking.closeScores()).isTrue();
    }

    @Test
    void offersLookAlikesOnlyWhenNothingMatched() {
        ScoredCounterparty lookAlikeByName = scored("А", 0.4, 0, null);
        ScoredCounterparty lookAlikeByVector = scored("Б", 0.1, 0.6, null);
        ScoredCounterparty unrelated = scored("В", 0.39, 0.59, null);

        CandidateRanking ranking =
                CandidateRanking.of(List.of(unrelated, lookAlikeByVector, lookAlikeByName), SETTINGS, LIMIT);

        assertThat(ranking.candidates()).isEmpty();
        assertThat(ranking.similar()).containsExactly(lookAlikeByName, lookAlikeByVector);
        assertThat(ranking.closeScores()).isFalse();
    }

    @Test
    void cutsLookAlikesToLimit() {
        CandidateRanking ranking = CandidateRanking.of(
                List.of(scored("А", 0.5, 0, null), scored("Б", 0.6, 0, null), scored("В", 0.45, 0, null)),
                SETTINGS, 2);

        assertThat(ranking.similar()).extracting(ScoredCounterparty::name).containsExactly("Б", "А");
    }

    @Test
    void isEmptyWhenNothingFound() {
        CandidateRanking ranking = CandidateRanking.of(List.of(), SETTINGS, LIMIT);

        assertThat(ranking.candidates()).isEmpty();
        assertThat(ranking.similar()).isEmpty();
        assertThat(ranking.closeScores()).isFalse();
    }

    private static CandidateRanking ranking(double bestScore, double nextScore) {
        return CandidateRanking.of(
                List.of(scored("А", bestScore, 0, null), scored("Б", nextScore, 0, null)), SETTINGS, LIMIT);
    }

    private static ScoredCounterparty scored(
            String name, double nameSimilarity, double vectorSimilarity, @Nullable Double rerankScore) {
        return new ScoredCounterparty(
                "unp-" + name, name, nameSimilarity, vectorSimilarity, rerankScore, Set.of(MatchMethod.TRIGRAM));
    }
}
