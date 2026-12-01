package by.bankagent.retrieval.glossary;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import by.bankagent.contracts.retrieval.GlossaryCategory;
import by.bankagent.contracts.retrieval.GlossaryMatch;
import by.bankagent.contracts.retrieval.GlossaryTerm;
import by.bankagent.contracts.retrieval.NormalizeTextResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TextNormalizerTest {

    private static final GlossaryTerm PAYMENT_ORDER = term("платёжка", "платёжное поручение", GlossaryCategory.JARGON);
    private static final GlossaryTerm CASH = term("нал", "наличные деньги", GlossaryCategory.JARGON);
    private static final GlossaryTerm SOCIAL_FUND = term("соцстрах", "ФСЗН", GlossaryCategory.JARGON);
    private static final GlossaryTerm SALARY = term("зп", "заработная плата", GlossaryCategory.ABBREVIATION);
    private static final GlossaryTerm ACCOUNT = term("р/с", "расчётный счёт", GlossaryCategory.ABBREVIATION);
    private static final GlossaryTerm VAT = term("ндс", "налог на добавленную стоимость (НДС)", GlossaryCategory.ABBREVIATION);
    private static final GlossaryTerm THROW = term("кинь", "переведи", GlossaryCategory.COMMAND);
    private static final GlossaryTerm THROW_TO_ACCOUNT = term("кинь на счёт", "переведи на счёт", GlossaryCategory.COMMAND);
    private static final GlossaryTerm TOSS = term("закинь", "переведи", GlossaryCategory.COMMAND);
    private static final GlossaryTerm LAST_MONTH =
            term("в прошлом месяце", "за предыдущий календарный месяц", GlossaryCategory.PERIOD);
    private static final GlossaryTerm SINCE_NEW_YEAR =
            term("с начала года", "с 1 января текущего года по сегодня", GlossaryCategory.PERIOD);

    private final TextNormalizer normalizer = new TextNormalizer(List.of(
            PAYMENT_ORDER, CASH, SOCIAL_FUND, SALARY, ACCOUNT, VAT, THROW, THROW_TO_ACCOUNT, TOSS, LAST_MONTH,
            SINCE_NEW_YEAR));

    @Test
    void findsTermInAnotherCaseFormAndReplacesItWithCanonical() {
        NormalizeTextResponse response = normalizer.normalize("Найди последнюю платёжку на Бету");

        assertThat(response.originalText()).isEqualTo("Найди последнюю платёжку на Бету");
        assertThat(response.normalizedText()).isEqualTo("Найди последнюю платёжное поручение на Бету");
        assertThat(response.terms()).containsExactly(
                new GlossaryMatch("платёжку", "платёжка", "платёжное поручение", GlossaryCategory.JARGON));
    }

    @ParameterizedTest
    @ValueSource(strings = {"платежка", "платежку", "ПЛАТЁЖКОЙ", "ПлАтЕжКи", "платёжками"})
    void ignoresCaseAndYoOfJargon(String written) {
        NormalizeTextResponse response = normalizer.normalize("где " + written + "?");

        assertThat(response.terms()).extracting(GlossaryMatch::matchedText).containsExactly(written);
        assertThat(response.terms()).extracting(GlossaryMatch::term).containsExactly("платёжка");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "покажи канал оплаты", "безналичный расчёт", "зпт и точка", "налог уплачен", "кинул", "кино про банк",
            "закинули", "соцстрахование"})
    void doesNotFindTermInsideAnotherWord(String text) {
        NormalizeTextResponse response = normalizer.normalize(text);

        assertThat(response.terms()).isEmpty();
        assertThat(response.normalizedText()).isEqualTo(text);
    }

    @Test
    void findsTermThatItselfEndsLikeCaseEnding() {
        assertThat(normalizer.normalize("плати в соцстрах").terms())
                .extracting(GlossaryMatch::matchedText).containsExactly("соцстрах");
        assertThat(normalizer.normalize("платёж для соцстраха").terms())
                .extracting(GlossaryMatch::matchedText).containsExactly("соцстраха");
    }

    @Test
    void matchesAbbreviationOnlyAsWritten() {
        assertThat(normalizer.normalize("Когда ЗП?").terms())
                .containsExactly(new GlossaryMatch("ЗП", "зп", "заработная плата", GlossaryCategory.ABBREVIATION));
        assertThat(normalizer.normalize("нет зпа").terms()).isEmpty();
    }

    @Test
    void findsAbbreviationWithSlash() {
        NormalizeTextResponse response = normalizer.normalize("Что по остаткам на р/с?");

        assertThat(response.normalizedText()).isEqualTo("Что по остаткам на расчётный счёт?");
        assertThat(response.terms()).extracting(GlossaryMatch::matchedText).containsExactly("р/с");
    }

    @Test
    void prefersLongestTermStartingAtTheSameWord() {
        NormalizeTextResponse response = normalizer.normalize("кинь на счёт Альфы 100 рублей");

        assertThat(response.terms()).extracting(GlossaryMatch::term).containsExactly("кинь на счёт");
        assertThat(response.normalizedText()).isEqualTo("переведи на счёт Альфы 100 рублей");
    }

    @Test
    void fallsBackToShorterTermWhenLongerDoesNotContinue() {
        NormalizeTextResponse response = normalizer.normalize("кинь на карту");

        assertThat(response.terms()).extracting(GlossaryMatch::term).containsExactly("кинь");
        assertThat(response.normalizedText()).isEqualTo("переведи на карту");
    }

    @Test
    void doesNotMatchTermCutByEndOfText() {
        assertThat(normalizer.normalize("что было в прошлом").terms()).isEmpty();
    }

    @Test
    void findsSeveralTermsInOrderAndKeepsTheRestOfTheText() {
        NormalizeTextResponse response =
                normalizer.normalize("Закинь Бете 5 тысяч, как в прошлом месяце; с начала года - сколько НДС?");

        assertThat(response.terms()).extracting(GlossaryMatch::matchedText)
                .containsExactly("Закинь", "в прошлом месяце", "с начала года", "НДС");
        assertThat(response.terms()).extracting(GlossaryMatch::category).containsExactly(
                GlossaryCategory.COMMAND, GlossaryCategory.PERIOD, GlossaryCategory.PERIOD,
                GlossaryCategory.ABBREVIATION);
        assertThat(response.normalizedText()).isEqualTo(
                "Переведи Бете 5 тысяч, как за предыдущий календарный месяц; "
                        + "с 1 января текущего года по сегодня - сколько налог на добавленную стоимость (НДС)?");
    }

    @Test
    void capitalizesCanonicalOnlyForCapitalizedWord() {
        assertThat(normalizer.normalize("Закинь сто").normalizedText()).isEqualTo("Переведи сто");
        assertThat(normalizer.normalize("закинь сто").normalizedText()).isEqualTo("переведи сто");
        assertThat(normalizer.normalize("ЗАКИНЬ сто").normalizedText()).isEqualTo("переведи сто");
    }

    @Test
    void returnsTextUnchangedWhenNothingFound() {
        NormalizeTextResponse response = normalizer.normalize("Сколько у меня сейчас на счетах?");

        assertThat(response.originalText()).isEqualTo("Сколько у меня сейчас на счетах?");
        assertThat(response.normalizedText()).isEqualTo("Сколько у меня сейчас на счетах?");
        assertThat(response.terms()).isEmpty();
    }

    @Test
    void findsNothingWithEmptyGlossary() {
        assertThat(new TextNormalizer(List.of()).normalize("закинь нал").terms()).isEmpty();
    }

    private static GlossaryTerm term(String term, String canonical, GlossaryCategory category) {
        return new GlossaryTerm(term, canonical, category, "ru");
    }
}
