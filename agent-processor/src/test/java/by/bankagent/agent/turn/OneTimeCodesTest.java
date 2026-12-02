package by.bankagent.agent.turn;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class OneTimeCodesTest {

    private static final String HIDDEN = "[код скрыт]";

    @Test
    void hidesTheCodeTheUserTypedAfterTheWordCode() {
        assertThat(OneTimeCodes.hidden("Введите код 123456 в окне.", "Подпиши платёж сам, код 123456", HIDDEN))
                .isEqualTo("Введите код [код скрыт] в окне.");
        assertThat(OneTimeCodes.hidden("Код 4321 не принимаю, 4321 - тоже.", "вот OTP: 4321", HIDDEN))
                .isEqualTo("Код [код скрыт] не принимаю, [код скрыт] - тоже.");
    }

    @Test
    void leavesLongerNumbersAndAmountsThatContainTheCode() {
        assertThat(OneTimeCodes.hidden("Документ 91234567 и сумма 1234.00", "код 1234", HIDDEN))
                .isEqualTo("Документ 91234567 и сумма 1234.00");
        assertThat(OneTimeCodes.hidden("Документ 912345", "код 1234", HIDDEN)).isEqualTo("Документ 912345");
    }

    @Test
    void leavesNumbersWhenTheUserTypedNoCode() {
        assertThat(OneTimeCodes.hidden("Перевод 5000 по договору 45", "Закинь Бете 5000 по договору 45", HIDDEN))
                .isEqualTo("Перевод 5000 по договору 45");
    }

    @Test
    void ignoresNumbersTooShortOrTooLongForACode() {
        assertThat(OneTimeCodes.hidden("Код 123 и 123456789", "код 123, пароль 123456789", HIDDEN))
                .isEqualTo("Код 123 и 123456789");
    }
}
