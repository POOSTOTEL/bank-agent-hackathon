package by.bankagent.bankadapter.bank;

import static org.assertj.core.api.Assertions.assertThat;

import by.bankagent.contracts.common.BankOperation;
import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.platform.error.ApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class BankErrorTranslatorTest {

    @ParameterizedTest
    @CsvSource({
            "CLIENT_PROFILE,  404, CLIENT_NOT_FOUND",
            "COUNTERPARTIES,  404, CLIENT_NOT_FOUND",
            "DOCUMENT_LIST,   404, CLIENT_NOT_FOUND",
            "DOCUMENT_CREATE, 404, CLIENT_NOT_FOUND",
            "ACCOUNT_BALANCE, 404, ACCOUNT_NOT_FOUND",
            "DOCUMENT_FILL,   404, DOCUMENT_NOT_FOUND",
            "DOCUMENT_SIGN,   404, DOCUMENT_NOT_FOUND",
            "DOCUMENT_FILL,   409, DOCUMENT_STATE_CONFLICT",
            "DOCUMENT_SIGN,   409, DOCUMENT_STATE_CONFLICT",
            "DOCUMENT_CREATE, 409, BANK_REJECTED_REQUEST",
            "DOCUMENT_FILL,   422, REQUISITE_INVALID",
            "DOCUMENT_SIGN,   422, SIGNATURE_REJECTED",
            "DOCUMENT_LIST,   422, BANK_REJECTED_REQUEST",
            "ACCOUNT_BALANCE, 502, BANK_UNAVAILABLE",
            "ACCOUNT_BALANCE, 504, BANK_TIMEOUT",
            "DOCUMENT_SIGN,   504, BANK_TIMEOUT",
            "CLIENT_PROFILE,  500, BANK_UNAVAILABLE",
            "DOCUMENT_SIGN,   503, BANK_UNAVAILABLE",
            "DOCUMENT_LIST,   599, BANK_UNAVAILABLE",
    })
    void mapsTheStatusOfABankMethodToTheCommonCode(BankOperation operation, int status, CommonErrorCode expected) {
        assertThat(BankErrorTranslator.codeOf(operation, status)).isEqualTo(expected);
    }

    @ParameterizedTest
    @EnumSource(BankOperation.class)
    void treatsAMalformedOrUnauthorizedRequestAsOurDefectForEveryMethod(BankOperation operation) {
        assertThat(BankErrorTranslator.codeOf(operation, 400)).isEqualTo(CommonErrorCode.BANK_REJECTED_REQUEST);
        assertThat(BankErrorTranslator.codeOf(operation, 401)).isEqualTo(CommonErrorCode.BANK_REJECTED_REQUEST);
        assertThat(BankErrorTranslator.codeOf(operation, 499)).isEqualTo(CommonErrorCode.BANK_REJECTED_REQUEST);
    }

    @ParameterizedTest
    @EnumSource(BankOperation.class)
    void reportsDeniedAccessForEveryMethod(BankOperation operation) {
        assertThat(BankErrorTranslator.codeOf(operation, 403)).isEqualTo(CommonErrorCode.ACCESS_DENIED);
    }

    @Test
    void onlyServerErrorsAreWorthRepeating() {
        assertThat(BankErrorTranslator.codeOf(BankOperation.DOCUMENT_LIST, 500).retryable()).isTrue();
        assertThat(BankErrorTranslator.codeOf(BankOperation.DOCUMENT_LIST, 504).retryable()).isTrue();
        assertThat(BankErrorTranslator.codeOf(BankOperation.DOCUMENT_LIST, 404).retryable()).isFalse();
        assertThat(BankErrorTranslator.codeOf(BankOperation.DOCUMENT_FILL, 422).retryable()).isFalse();
    }

    @Test
    void passesTheBankReasonOfARefusedRequisiteAsTheMessageArgument() {
        BankErrorResponse refusal = new BankErrorResponse(422, null, "Некорректный БИК банка получателя");

        ApiException failure = BankErrorTranslator.translate(BankOperation.DOCUMENT_FILL, refusal);

        assertThat(failure.errorCode()).isEqualTo(CommonErrorCode.REQUISITE_INVALID);
        assertThat(failure.messageArguments()).containsExactly("Некорректный БИК банка получателя");
        assertThat(failure.getCause()).isSameAs(refusal);
    }

    @Test
    void namesTheStatusWhenTheBankGaveNoReasonForARefusedRequisite() {
        ApiException failure = BankErrorTranslator.translate(
                BankOperation.DOCUMENT_FILL, new BankErrorResponse(422, null, null));

        assertThat(failure.messageArguments()).containsExactly("HTTP 422");
    }

    @Test
    void keepsOtherErrorsFreeOfMessageArguments() {
        ApiException failure = BankErrorTranslator.translate(
                BankOperation.DOCUMENT_SIGN, new BankErrorResponse(422, null, "Неверный код подтверждения"));

        assertThat(failure.errorCode()).isEqualTo(CommonErrorCode.SIGNATURE_REJECTED);
        assertThat(failure.messageArguments()).isEmpty();
    }
}
