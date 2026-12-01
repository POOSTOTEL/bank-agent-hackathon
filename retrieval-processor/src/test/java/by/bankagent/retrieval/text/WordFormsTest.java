package by.bankagent.retrieval.text;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class WordFormsTest {

    @Test
    void foldsCaseAndYo() {
        assertThat(WordForms.fold("ПлАтЁжКу")).isEqualTo("платежку");
    }

    @ParameterizedTest
    @CsvSource({
            "платежку, платежк",
            "платежка, платежк",
            "астре, астр",
            "астра, астр",
            "вектору, вектор",
            "вектором, вектор",
            "нала, нал",
            "дома, дом",
            "транзакции, транзакц",
            "транзакцию, транзакц",
            "контрагентами, контрагент",
    })
    void stripsOneCaseEnding(String word, String stem) {
        assertThat(WordForms.stem(word)).isEqualTo(stem);
    }

    @ParameterizedTest
    @CsvSource({"вектор", "нал", "зп", "ома", "кинь", "единый", "плюс"})
    void keepsWordWithoutCaseEndingOrTooShortForStem(String word) {
        assertThat(WordForms.stem(word)).isEqualTo(word);
    }
}
