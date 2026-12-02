package by.bankagent.agent.tool;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class StatedAmountsTest {

    @Test
    void findsAmountTheUserWroteWithMinusSign() {
        assertThat(StatedAmounts.negatedByUser(new BigDecimal("500.00"), List.of("Переведи Альфе -500 рублей за товары")))
                .isTrue();
    }

    @Test
    void findsMinusSignInEarlierMessageOfTheChat() {
        List<String> userTexts = List.of("Переведи Альфе -500 рублей за товары", "С первого");

        assertThat(StatedAmounts.negatedByUser(new BigDecimal("500"), userTexts)).isTrue();
    }

    @Test
    void readsMinusWrittenAsWordDashOrWithSpaceAndFractionWithComma() {
        assertThat(StatedAmounts.negatedByUser(new BigDecimal("500"), List.of("переведи минус 500 рублей"))).isTrue();
        assertThat(StatedAmounts.negatedByUser(new BigDecimal("500"), List.of("переведи − 500 рублей"))).isTrue();
        assertThat(StatedAmounts.negatedByUser(new BigDecimal("12.50"), List.of("переведи -12,50"))).isTrue();
        assertThat(StatedAmounts.negatedByUser(new BigDecimal("5000"), List.of("переведи -5 000 рублей"))).isTrue();
    }

    @Test
    void acceptsAmountTheUserAlsoWroteWithoutSign() {
        List<String> userTexts = List.of("Переведи Альфе -500 рублей", "Ошибся, переведи 500");

        assertThat(StatedAmounts.negatedByUser(new BigDecimal("500.00"), userTexts)).isFalse();
    }

    @Test
    void acceptsPositiveAmountAndOtherNegativeNumbers() {
        assertThat(StatedAmounts.negatedByUser(new BigDecimal("500"), List.of("Переведи Альфе 500 рублей"))).isFalse();
        assertThat(StatedAmounts.negatedByUser(new BigDecimal("50"), List.of("Переведи Альфе -500 рублей"))).isFalse();
        assertThat(StatedAmounts.negatedByUser(new BigDecimal("500"), List.of("Переведи Альфе -500.01"))).isFalse();
    }

    @Test
    void doesNotTakeHyphenInsideDatesOrNumbersForMinus() {
        assertThat(StatedAmounts.negatedByUser(new BigDecimal("12"), List.of("Оплата по счёту от 2026-12-01"))).isFalse();
        assertThat(StatedAmounts.negatedByUser(new BigDecimal("45"), List.of("По договору А-45 пять тысяч"))).isFalse();
    }

    @Test
    void takesDashWithSpaceAfterItForSeparatorNotMinus() {
        assertThat(StatedAmounts.negatedByUser(new BigDecimal("900"), List.of("Отправь - 900 Альфе"))).isFalse();
        assertThat(StatedAmounts.negatedByUser(new BigDecimal("900"), List.of("Отправь – 900 Альфе"))).isFalse();
        assertThat(StatedAmounts.negatedByUser(new BigDecimal("900"), List.of("Альфе — 900 рублей"))).isFalse();
        assertThat(StatedAmounts.negatedByUser(new BigDecimal("900"), List.of("-  900 Альфе"))).isFalse();
    }

    @Test
    void takesSignWrittenRightBeforeNumberForMinus() {
        assertThat(StatedAmounts.negatedByUser(new BigDecimal("900"), List.of("-900 Альфе"))).isTrue();
        assertThat(StatedAmounts.negatedByUser(new BigDecimal("900"), List.of("Отправь –900 Альфе"))).isTrue();
        assertThat(StatedAmounts.negatedByUser(new BigDecimal("900"), List.of("Сумма: (-900)"))).isTrue();
        assertThat(StatedAmounts.negatedByUser(new BigDecimal("900"), List.of("переведи минус900"))).isTrue();
        assertThat(StatedAmounts.negatedByUser(new BigDecimal("1000.50"), List.of("переведи -1 000,50"))).isTrue();
        assertThat(StatedAmounts.negatedByUser(new BigDecimal("1000.50"), List.of("переведи -1 000.50"))).isTrue();
    }

    @Test
    void doesNotTakeArithmeticOrPlusSignForMinus() {
        assertThat(StatedAmounts.negatedByUser(new BigDecimal("100"), List.of("Переведи 1000-100 Альфе"))).isFalse();
        assertThat(StatedAmounts.negatedByUser(new BigDecimal("100"), List.of("Переведи 1000 - 100 Альфе"))).isFalse();
        assertThat(StatedAmounts.negatedByUser(new BigDecimal("900"), List.of("Переведи +900 Альфе"))).isFalse();
    }

    @Test
    void acceptsAmountOnceTheUserConfirmedItAfterTheMinus() {
        assertThat(StatedAmounts.negatedByUser(new BigDecimal("900"), List.of("Отправь -900 Альфе", "Подтверждаю")))
                .isFalse();
        assertThat(StatedAmounts.negatedByUser(new BigDecimal("900"), List.of("Отправь -900 Альфе", "Да, верно!")))
                .isFalse();
        assertThat(StatedAmounts.negatedByUser(
                new BigDecimal("900"), List.of("Отправь -900 Альфе", "Да, я имел в виду Дельту"))).isTrue();
    }

    @Test
    void keepsAmountOfTheWholeClarificationDialog() {
        List<String> userTexts = List.of(
                "Кому я могу отправить деньги?",
                "Отправь - 900 Альфе",
                "Да, я имел в виду Дельту",
                "Подтверждаю",
                "Назначение платежа - оплата за поставку детских кроватей");

        assertThat(StatedAmounts.negatedByUser(new BigDecimal("900"), userTexts)).isFalse();
    }

    @Test
    void leavesNegativeAmountOfTheModelToThePaymentService() {
        assertThat(StatedAmounts.negatedByUser(new BigDecimal("-500"), List.of("Переведи -500"))).isFalse();
    }
}
