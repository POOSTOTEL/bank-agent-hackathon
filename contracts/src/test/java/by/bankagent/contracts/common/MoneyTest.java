package by.bankagent.contracts.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

class MoneyTest {

    private final JsonMapper mapper = JsonMapper.builder().build();

    @ParameterizedTest
    @CsvSource({
            "1250, 1250.00",
            "1250.5, 1250.50",
            "1250.50, 1250.50",
            "1250.000, 1250.00",
            "0, 0.00",
            "1000, 1000.00",
            "-500, -500.00",
            "100.999, 100.999",
            "0.075, 0.075"
    })
    void keepsAtLeastTwoFractionDigitsAndDropsFurtherTrailingZeros(String input, String canonical) {
        assertThat(Money.parse(input)).hasToString(canonical);
    }

    @Test
    void treatsAmountsThatDifferOnlyInTrailingZerosAsEqual() {
        assertThat(Money.parse("1250")).isEqualTo(Money.parse("1250.000"))
                .hasSameHashCodeAs(Money.parse("1250.00"));
        assertThat(new Money(new BigDecimal("1E+3"))).isEqualTo(Money.parse("1000.00"));
    }

    @Test
    void neverRoundsAnOverPreciseAmount() {
        assertThat(Money.parse("100.999").amount()).isEqualByComparingTo("100.999");
    }

    @Test
    void ignoresSurroundingWhitespace() {
        assertThat(Money.parse(" 15.20 ")).isEqualTo(Money.parse("15.20"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "abc", "1e3", "+5", "5,50", "5 000", "5.", ".5", "--5", "5.5.5"})
    void rejectsTextThatIsNotAPlainDecimal(String text) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Money.parse(text))
                .withMessageContaining("decimal string");
    }

    @Test
    void writesJsonAsDecimalString() {
        assertThat(mapper.writeValueAsString(Money.parse("5000"))).isEqualTo("\"5000.00\"");
    }

    @Test
    void readsJsonDecimalString() {
        assertThat(mapper.readValue("\"840.50\"", Money.class)).isEqualTo(Money.parse("840.5"));
    }

    @Test
    void rejectsMalformedJsonString() {
        assertThatThrownBy(() -> mapper.readValue("\"12,5\"", Money.class))
                .isInstanceOf(JacksonException.class);
    }

    @Test
    void readsAndWritesMoneyInsideARecord() {
        Holder holder = mapper.readValue("{\"amount\":\"0.10\"}", Holder.class);

        assertThat(holder.amount().amount()).isEqualByComparingTo("0.1");
        assertThat(mapper.writeValueAsString(holder)).isEqualTo("{\"amount\":\"0.10\"}");
    }

    record Holder(Money amount) {
    }
}
