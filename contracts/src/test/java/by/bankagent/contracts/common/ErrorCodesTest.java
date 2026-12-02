package by.bankagent.contracts.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import by.bankagent.contracts.agent.AgentErrorCode;
import by.bankagent.contracts.forecast.ForecastErrorCode;
import by.bankagent.contracts.llm.LlmErrorCode;
import by.bankagent.contracts.payment.PaymentErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ErrorCodesTest {

    private static final List<ErrorCode> ALL_CODES = Stream.of(
                    CommonErrorCode.values(),
                    PaymentErrorCode.values(),
                    ForecastErrorCode.values(),
                    AgentErrorCode.values(),
                    LlmErrorCode.values())
            .flatMap(Arrays::stream)
            .map(ErrorCode.class::cast)
            .toList();

    @Test
    void everyCodeIsUniqueAcrossServices() {
        assertThat(ALL_CODES).extracting(ErrorCode::code).doesNotHaveDuplicates();
    }

    @Test
    void codeEqualsEnumConstantName() {
        assertThat(ALL_CODES).allSatisfy(code -> assertThat(code.code()).isEqualTo(((Enum<?>) code).name()));
    }

    /** Statuses fixed by the architecture, section 7. */
    @ParameterizedTest
    @CsvSource({
            "CLIENT_NOT_FOUND, 404, false",
            "ACCOUNT_NOT_FOUND, 404, false",
            "DOCUMENT_NOT_FOUND, 404, false",
            "NOT_FOUND, 404, false",
            "ACCESS_DENIED, 403, false",
            "UNAUTHORIZED, 401, false",
            "DOCUMENT_STATE_CONFLICT, 409, false",
            "REQUISITE_INVALID, 422, false",
            "SIGNATURE_REJECTED, 422, false",
            "VALIDATION_FAILED, 422, false",
            "MALFORMED_REQUEST, 400, false",
            "METHOD_NOT_ALLOWED, 405, false",
            "BANK_UNAVAILABLE, 502, true",
            "BANK_REJECTED_REQUEST, 502, false",
            "BANK_TIMEOUT, 504, true",
            "DEPENDENCY_UNAVAILABLE, 503, true",
            "DEPENDENCY_TIMEOUT, 504, true",
            "INTERNAL_ERROR, 500, false"
    })
    void commonCodeHasItsStatusAndRetryability(CommonErrorCode code, int httpStatus, boolean retryable) {
        assertThat(code.httpStatus()).isEqualTo(httpStatus);
        assertThat(code.retryable()).isEqualTo(retryable);
    }

    @Test
    void everyCommonCodeIsCoveredByTheStatusTable() {
        assertThat(CommonErrorCode.values()).hasSize(18);
    }

    @ParameterizedTest
    @CsvSource({
            "OTP_INVALID, 422",
            "INTENT_EXPIRED, 409",
            "INTENT_ALREADY_FINAL, 409",
            "REQUISITES_MISMATCH, 409",
            "INTENT_NOT_FOUND, 404",
            "COUNTERPARTY_NOT_FOUND, 404",
            "COUNTERPARTY_AMBIGUOUS, 422",
            "PAYMENT_CLARIFICATION_REQUIRED, 422",
            "PAYMENT_AMOUNT_INVALID, 422",
            "PAYMENT_DETAILS_MISSING, 422",
            "PAYMENT_SOURCE_INVALID, 422",
            "PAYMENT_CURRENCY_UNAVAILABLE, 422",
            "PAYMENT_AMOUNT_IN_OTHER_CURRENCY, 422",
            "PAYMENT_ALREADY_PREPARED_IN_TURN, 409",
            "OWN_ACCOUNT_TRANSFER_UNAVAILABLE, 422"
    })
    void paymentCodeHasItsStatusAndIsNeverRetryable(PaymentErrorCode code, int httpStatus) {
        assertThat(code.httpStatus()).isEqualTo(httpStatus);
        assertThat(code.retryable()).isFalse();
    }

    @Test
    void unavailableModelIsRetryableServiceUnavailable() {
        assertThat(LlmErrorCode.LLM_UNAVAILABLE.httpStatus()).isEqualTo(503);
        assertThat(LlmErrorCode.LLM_UNAVAILABLE.retryable()).isTrue();
        assertThat(LlmErrorCode.LLM_INVALID_OUTPUT.httpStatus()).isEqualTo(502);
        assertThat(LlmErrorCode.LLM_INVALID_OUTPUT.retryable()).isFalse();
        assertThat(LlmErrorCode.MODEL_PROFILE_NOT_FOUND.httpStatus()).isEqualTo(404);
        assertThat(LlmErrorCode.SPEECH_NOT_RECOGNIZED.httpStatus()).isEqualTo(422);
    }

    @Test
    void forecastAndAgentCodesAreClientErrors() {
        assertThat(ForecastErrorCode.values()).allSatisfy(code -> {
            assertThat(code.httpStatus()).isEqualTo(422);
            assertThat(code.retryable()).isFalse();
        });
        assertThat(AgentErrorCode.values()).allSatisfy(code -> {
            assertThat(code.httpStatus()).isEqualTo(404);
            assertThat(code.retryable()).isFalse();
        });
    }
}
