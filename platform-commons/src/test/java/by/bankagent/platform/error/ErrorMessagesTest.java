package by.bankagent.platform.error;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import java.util.Map;

import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.platform.support.ProbeErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class ErrorMessagesTest {

    private static final Locale RUSSIAN = Locale.of("ru");

    private final ErrorMessages messages = new ErrorMessages();

    @ParameterizedTest
    @EnumSource(CommonErrorCode.class)
    void everyCommonCodeHasItsOwnTextInBothLanguages(CommonErrorCode code) {
        String russian = messages.text(code, RUSSIAN);
        String english = messages.text(code, Locale.ENGLISH);

        assertThat(russian).isNotBlank().doesNotContain(code.code()).isNotEqualTo(english);
        assertThat(english).isNotBlank().doesNotContain(code.code());
    }

    @Test
    void commonCodesDoNotShareATextWithinALanguage() {
        assertThat(CommonErrorCode.values())
                .extracting(code -> messages.text(code, RUSSIAN))
                .doesNotHaveDuplicates();
        assertThat(CommonErrorCode.values())
                .extracting(code -> messages.text(code, Locale.ENGLISH))
                .doesNotHaveDuplicates();
    }

    @Test
    void fallsBackToRussianForAnUnsupportedLanguage() {
        assertThat(messages.text(CommonErrorCode.NOT_FOUND, Locale.GERMAN))
                .isEqualTo("Запрошенный объект не найден.");
    }

    @Test
    void readsTheServiceBundleBeforeThePlatformOne() {
        assertThat(messages.text(ProbeErrorCode.PROBE_LIMIT_EXCEEDED, Locale.ENGLISH, 5))
                .isEqualTo("The attempt limit is exceeded: 5.");
    }

    @Test
    void prefersTheTextReceivedFromAnotherService() {
        ApiException remote = ApiException.remote(
                new RemoteErrorCode("BANK_UNAVAILABLE", 502, true), "Bank is down.", Map.of());
        ApiException local = new ApiException(CommonErrorCode.BANK_UNAVAILABLE);

        assertThat(messages.detail(remote, RUSSIAN)).isEqualTo("Bank is down.");
        assertThat(messages.detail(local, RUSSIAN))
                .isEqualTo("Банк временно недоступен. Попробуйте повторить запрос через минуту.");
    }
}
