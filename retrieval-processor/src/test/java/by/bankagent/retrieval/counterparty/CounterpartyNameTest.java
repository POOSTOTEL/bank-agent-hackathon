package by.bankagent.retrieval.counterparty;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CounterpartyNameTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "ООО АСТРА | астра",
            "ООО \"АСТРА\" | астра",
            "ооо «Вектор Плюс» | вектор плюс",
            "'ОАО СБЕР БАНК, зарплатный проект' | сбер банк зарплатный проект",
            "ООО Бизнес-центр Меридиан | бизнес центр меридиан",
            "Общество с ограниченной ответственностью «Ёлка» | елка",
            "Открытое акционерное общество Заря | заря",
            "Акционерное общество Заря | заря",
            "Частное торговое унитарное предприятие Ромашка | ромашка",
            "ИП Васин | васин",
            "Astra LLC | астра",
            "OOO Astra | астра",
            "IP Vasin | васин",
            "Налоговая инспекция Северного района | налоговая инспекция северного района",
            "  Альфе   | альфе",
            "Завод №5 | завод 5",
            "Купол | купол",
    })
    void normalizesName(String name, String normalized) {
        assertThat(CounterpartyName.normalize(name)).isEqualTo(normalized);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"ООО | ооо", "ИП | ип", "Акционерное общество | акционерное общество"})
    void keepsNameThatIsOnlyLegalForm(String name, String normalized) {
        assertThat(CounterpartyName.normalize(name)).isEqualTo(normalized);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"\"\" | ''", "«» | ''", "-- | ''"})
    void givesEmptyNameForPunctuationOnly(String name, String normalized) {
        assertThat(CounterpartyName.normalize(name)).isEqualTo(normalized);
    }
}
