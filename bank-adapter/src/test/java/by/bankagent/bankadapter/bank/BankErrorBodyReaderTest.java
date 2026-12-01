package by.bankagent.bankadapter.bank;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;

import by.bankagent.bankadapter.support.BankJson;
import org.junit.jupiter.api.Test;

class BankErrorBodyReaderTest {

    private final BankErrorBodyReader reader = new BankErrorBodyReader();

    @Test
    void readsTheMessageOfTheCommonFormat() {
        BankErrorResponse error = read(404, BankJson.error(404, "Клиент с id=2000000020 не найден"));

        assertThat(error.status()).isEqualTo(404);
        assertThat(error.bankCode()).isNull();
        assertThat(error.bankMessage()).isEqualTo("Клиент с id=2000000020 не найден");
    }

    @Test
    void readsCodeAndMessageOfTheBalanceFormat() {
        BankErrorResponse error = read(404, BankJson.codedError("ACCOUNT_NOT_FOUND", "Счет BY02 не найден"));

        assertThat(error.status()).isEqualTo(404);
        assertThat(error.bankCode()).isEqualTo("ACCOUNT_NOT_FOUND");
        assertThat(error.bankMessage()).isEqualTo("Счет BY02 не найден");
    }

    @Test
    void keepsTheStatusWhenTheBodyIsNotJson() {
        BankErrorResponse error = read(502, "<html>Bad Gateway</html>");

        assertThat(error.status()).isEqualTo(502);
        assertThat(error.bankCode()).isNull();
        assertThat(error.bankMessage()).isNull();
    }

    @Test
    void keepsTheStatusWhenTheBodyIsEmpty() {
        BankErrorResponse error = read(500, "");

        assertThat(error.status()).isEqualTo(500);
        assertThat(error.bankMessage()).isNull();
    }

    @Test
    void treatsABlankMessageAsAbsent() {
        BankErrorResponse error = read(422, """
                {"status": 422, "error": "Unprocessable Entity", "message": "  "}""");

        assertThat(error.bankMessage()).isNull();
    }

    private BankErrorResponse read(int status, String body) {
        return reader.read(status, body.getBytes(StandardCharsets.UTF_8));
    }
}
