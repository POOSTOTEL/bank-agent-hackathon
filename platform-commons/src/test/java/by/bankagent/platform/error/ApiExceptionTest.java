package by.bankagent.platform.error;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.contracts.payment.PaymentErrorCode;
import org.junit.jupiter.api.Test;

class ApiExceptionTest {

    @Test
    void keepsCodeArgumentsAndCauseOfALocalError() {
        IllegalStateException cause = new IllegalStateException("socket closed");

        ApiException exception = new ApiException(CommonErrorCode.BANK_TIMEOUT, cause, "balance", 3);

        assertThat(exception.errorCode()).isEqualTo(CommonErrorCode.BANK_TIMEOUT);
        assertThat(exception.messageArguments()).containsExactly("balance", 3);
        assertThat(exception.getCause()).isSameAs(cause);
        assertThat(exception.getMessage()).isEqualTo("BANK_TIMEOUT");
        assertThat(exception.remoteDetail()).isNull();
        assertThat(exception.properties()).isEmpty();
    }

    @Test
    void doesNotExposeItsArgumentArray() {
        ApiException exception = new ApiException(CommonErrorCode.NOT_FOUND, "first");

        exception.messageArguments()[0] = "changed";

        assertThat(exception.messageArguments()).containsExactly("first");
    }

    @Test
    void keepsTextAndExtensionMembersOfARemoteError() {
        RemoteErrorCode code = new RemoteErrorCode("OTP_INVALID", 422, false);

        ApiException exception = ApiException.remote(code, "Неверный код.", Map.of("attemptsLeft", 1));

        assertThat(exception.errorCode()).isEqualTo(code);
        assertThat(exception.remoteDetail()).isEqualTo("Неверный код.");
        assertThat(exception.getMessage()).isEqualTo("OTP_INVALID: Неверный код.");
        assertThat(exception.properties()).containsExactly(Map.entry("attemptsLeft", 1));
    }

    @Test
    void comparesARemoteCodeWithTheContractConstantByName() {
        ApiException exception =
                ApiException.remote(new RemoteErrorCode("OTP_INVALID", 422, false), "Неверный код.", Map.of());

        assertThat(exception.hasCode(PaymentErrorCode.OTP_INVALID)).isTrue();
        assertThat(exception.hasCode(PaymentErrorCode.INTENT_EXPIRED)).isFalse();
    }

    @Test
    void collectsPropertiesInInsertionOrderAndKeepsThemReadOnly() {
        ApiException exception = new ApiException(CommonErrorCode.VALIDATION_FAILED)
                .withProperty("second", 2)
                .withProperty("first", 1);

        assertThat(exception.properties().keySet()).containsExactly("second", "first");
        assertThatThrownBy(() -> exception.properties().put("third", 3))
                .isInstanceOf(UnsupportedOperationException.class);
    }
}
