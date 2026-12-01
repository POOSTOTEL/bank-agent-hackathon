package by.bankagent.mock.account;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.ZoneId;

import by.bankagent.mock.common.BankMockProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class IbanTest {

    private static final String VALID_CHECKSUM = "BY65BPSB30121926726139330221";
    private static final String INVALID_CHECKSUM = "BY02BPSB30121962750139330010";

    @Test
    void acceptsBelarusianIbanOfTwentyEightCharacters() {
        assertThat(Iban.hasBelarusianFormat(VALID_CHECKSUM)).isTrue();
        assertThat(Iban.hasBelarusianFormat("BY86AKBB30120000012340000000")).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "DE65BPSB30121926726139330221",
            "BY65BPSB3012192672613933022",
            "BY65BPSB301219267261393302210",
            "BYA5BPSB30121926726139330221",
            "BY65bpsb30121926726139330221",
            "BY65BPSB3A121926726139330221",
            "BY65BPSB30121926726139330 21",
            " BY65BPSB30121926726139330221"
    })
    void rejectsValueThatDoesNotMatchBelarusianIbanMask(String value) {
        assertThat(Iban.hasBelarusianFormat(value)).isFalse();
    }

    @Test
    void verifiesMod97Checksum() {
        assertThat(Iban.hasValidChecksum(VALID_CHECKSUM)).isTrue();
        assertThat(Iban.hasValidChecksum(INVALID_CHECKSUM)).isFalse();
    }

    @Test
    void validatorIgnoresChecksumWhenVerificationIsOff() {
        IbanValidator validator = validator(false);

        assertThat(validator.isValid(INVALID_CHECKSUM)).isTrue();
        assertThat(validator.isValid("not-an-iban")).isFalse();
    }

    @Test
    void validatorRequiresChecksumWhenVerificationIsOn() {
        IbanValidator validator = validator(true);

        assertThat(validator.isValid(VALID_CHECKSUM)).isTrue();
        assertThat(validator.isValid(INVALID_CHECKSUM)).isFalse();
        assertThat(validator.isValid("not-an-iban")).isFalse();
    }

    private static IbanValidator validator(boolean verifyChecksum) {
        return new IbanValidator(new BankMockProperties(
                ZoneId.of("Europe/Minsk"), new BankMockProperties.Iban(verifyChecksum), null, null, null));
    }
}
