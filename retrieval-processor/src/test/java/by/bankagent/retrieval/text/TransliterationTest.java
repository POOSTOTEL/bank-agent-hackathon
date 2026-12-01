package by.bankagent.retrieval.text;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TransliterationTest {

    @ParameterizedTest
    @CsvSource({
            "astra, астра",
            "alfa, алфа",
            "alpha, алфа",
            "vector, вектор",
            "omicron, омикрон",
            "shchuka, щука",
            "zhuk, жук",
            "center, центер",
            "taxi, такси",
            "астра, астра",
            "завод5, завод5",
    })
    void writesLatinLettersInCyrillic(String latin, String cyrillic) {
        assertThat(Transliteration.toCyrillic(latin)).isEqualTo(cyrillic);
    }
}
