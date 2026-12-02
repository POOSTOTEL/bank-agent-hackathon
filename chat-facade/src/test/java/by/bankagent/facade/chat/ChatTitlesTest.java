package by.bankagent.facade.chat;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ChatTitlesTest {

    private static final String DEFAULT_TITLE = "Новый чат";

    @Test
    void fromFirstMessageCollapsesSpacesAndCutsAtWordBoundary() {
        String text = "  Покажи   последние платежи ООО Альфа за ноябрь и сравни их с октябрём пожалуйста ";

        String title = ChatTitles.fromFirstMessage(text);

        assertThat(title).isEqualTo("Покажи последние платежи ООО Альфа за ноябрь и…");
        assertThat(title).hasSize(47);
    }

    @Test
    void fromFirstMessageKeepsTextOfExactlyTheLimit() {
        String text = "а".repeat(23) + " " + "б".repeat(24);

        assertThat(ChatTitles.fromFirstMessage(text)).isEqualTo(text).hasSize(48);
    }

    @Test
    void fromFirstMessageCutsAtTheLimitWhenTheNextCharacterIsASpace() {
        String text = "а".repeat(23) + " " + "б".repeat(24) + " в";

        assertThat(ChatTitles.fromFirstMessage(text)).isEqualTo("а".repeat(23) + " " + "б".repeat(24) + "…");
    }

    @Test
    void fromFirstMessageHandlesLongWordAndBlankText() {
        assertThat(ChatTitles.fromFirstMessage("а".repeat(200))).isEqualTo("а".repeat(48) + "…");
        assertThat(ChatTitles.fromFirstMessage("")).isEqualTo(DEFAULT_TITLE);
        assertThat(ChatTitles.fromFirstMessage("  \n\t ")).isEqualTo(DEFAULT_TITLE);
    }

    @Test
    void fromFirstMessageDropsIbanWrittenSolidOrInGroups() {
        assertThat(ChatTitles.fromFirstMessage("Оплати на счёт BY20BPSB30120000000000000000 завтра"))
                .isEqualTo("Оплати на счёт завтра");
        assertThat(ChatTitles.fromFirstMessage("Оплати на счёт BY20 BPSB 3012 0000 0000 0000 0000 завтра"))
                .isEqualTo("Оплати на счёт завтра");
        assertThat(ChatTitles.fromFirstMessage("счёт by20bpsb30120000000000000000")).isEqualTo("счёт");
    }

    @Test
    void fromFirstMessageDropsIbanWithLettersInTheAccountPart() {
        assertThat(ChatTitles.fromFirstMessage("Счёт BY20BPSB3012A0B0C0D0E0F0G0H0 оплатить"))
                .isEqualTo("Счёт оплатить");
        assertThat(ChatTitles.fromFirstMessage("Счёт BY20 BPSB 3012 A0B0 C0D0 E0F0 G0H0 оплатить"))
                .isEqualTo("Счёт оплатить");
    }

    @Test
    void fromFirstMessageDropsCardNumbersInGroups() {
        assertThat(ChatTitles.fromFirstMessage("Карта 4111 1111 1111 1111 заблокирована"))
                .isEqualTo("Карта заблокирована");
        assertThat(ChatTitles.fromFirstMessage("Курс 1234 5678 9012 неизвестен")).isEqualTo("Курс 1234 5678 9012 неизвестен");
    }

    @Test
    void fromFirstMessageDropsLongNumbersButKeepsShortOnes() {
        assertThat(ChatTitles.fromFirstMessage("Проверь УНП 190123456 и 12345678 рублей"))
                .isEqualTo("Проверь УНП и 12345678 рублей");
    }

    @Test
    void fromFirstMessageUsesDefaultTitleWhenOnlyNumbersAreLeft() {
        assertThat(ChatTitles.fromFirstMessage("BY20BPSB30120000000000000000")).isEqualTo(DEFAULT_TITLE);
        assertThat(ChatTitles.fromFirstMessage(" 190123456 ")).isEqualTo(DEFAULT_TITLE);
    }
}
