package by.bankagent.bankadapter.payment;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CurrencyCodesTest {

    @ParameterizedTest
    @CsvSource({"933, BYN", "840, USD", "978, EUR", "643, RUB"})
    void namesTheCurrenciesOfTheBankByTheirAlphabeticCode(String numericCode, String alphabeticCode) {
        assertThat(CurrencyCodes.alphabetic(numericCode)).contains(alphabeticCode);
    }

    @Test
    void knowsNoCurrencyForAnUnassignedCode() {
        assertThat(CurrencyCodes.alphabetic("000")).isEmpty();
        assertThat(CurrencyCodes.alphabetic("BYN")).isEmpty();
    }
}
