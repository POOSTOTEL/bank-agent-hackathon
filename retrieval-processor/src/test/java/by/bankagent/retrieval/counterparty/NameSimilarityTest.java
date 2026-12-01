package by.bankagent.retrieval.counterparty;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class NameSimilarityTest {

    private static final double PRECISION = 0.0001;

    @ParameterizedTest
    @CsvSource({
            "астра, астра",
            "астре, астра",
            "астрой, астра",
            "бете, бета",
            "вектору, вектор",
            "телекому, телеком",
            "сфера телеком, телеком сфера",
    })
    void scoresSameNameInAnyCaseFormAsExact(String query, String name) {
        assertThat(NameSimilarity.score(query, name)).isCloseTo(1.0, within(PRECISION));
    }

    @Test
    void scoresTypoByShareOfChangedLetters() {
        assertThat(NameSimilarity.score("алфе", "альфа")).isCloseTo(0.75, within(PRECISION));
        assertThat(NameSimilarity.score("вектра", "вектор")).isCloseTo(0.8333, within(PRECISION));
    }

    @Test
    void scoresTransliteratedNameAsExact() {
        assertThat(NameSimilarity.score(CounterpartyName.normalize("Astra"), CounterpartyName.normalize("ООО АСТРА")))
                .isCloseTo(1.0, within(PRECISION));
    }

    @Test
    void lowersScoreSlightlyForNameWordsNotMentionedInQuery() {
        assertThat(NameSimilarity.score("вектор", "вектор плюс")).isCloseTo(0.925, within(PRECISION));
        assertThat(NameSimilarity.score("меридиан", "бизнес центр меридиан")).isCloseTo(0.9, within(PRECISION));
    }

    @Test
    void requiresEveryQueryWordInName() {
        assertThat(NameSimilarity.score("вектор плюс", "вектор")).isCloseTo(0.5, within(PRECISION));
    }

    @Test
    void doesNotCountDifferentShortNamesAsTheSame() {
        assertThat(NameSimilarity.score("бете", "тета")).isCloseTo(0.5667, within(PRECISION));
    }

    @Test
    void scoresUnrelatedNamesLow() {
        assertThat(NameSimilarity.score("ромашка", "вектор")).isLessThan(0.3);
        assertThat(NameSimilarity.score("гамбит", "гамма")).isCloseTo(0.425, within(PRECISION));
    }

    @Test
    void scoresEmptyQueryOrNameAsZero() {
        assertThat(NameSimilarity.score("", "астра")).isZero();
        assertThat(NameSimilarity.score("астра", "")).isZero();
    }

    @ParameterizedTest
    @CsvSource({
            "астра, астра, 0",
            "астра, астры, 1",
            "астра, астр, 1",
            "астр, астра, 1",
            "гамам, гамма, 1",
            "агмма, гамма, 1",
            "альфа, алфе, 2",
            "плюс, вектор, 6",
            "'', абв, 3",
    })
    void countsEditsIncludingSwapOfAdjacentLetters(String first, String second, int distance) {
        assertThat(NameSimilarity.editDistance(first, second)).isEqualTo(distance);
    }
}
