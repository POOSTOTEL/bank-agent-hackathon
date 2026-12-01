package by.bankagent.bankadapter.bank;

import by.bankagent.contracts.common.BankOperation;
import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.platform.error.ApiException;
import org.springframework.http.HttpStatus;

/** Maps an error status of a bank method to the common error code (architecture, section 7). */
final class BankErrorTranslator {

    private static final int SERVER_ERRORS_FROM = 500;

    private BankErrorTranslator() {
    }

    static ApiException translate(BankOperation operation, BankErrorResponse response) {
        CommonErrorCode code = codeOf(operation, response.status());
        if (code == CommonErrorCode.REQUISITE_INVALID) {
            return new ApiException(code, response, reasonOf(response));
        }
        return new ApiException(code, response);
    }

    static CommonErrorCode codeOf(BankOperation operation, int status) {
        if (status == HttpStatus.GATEWAY_TIMEOUT.value()) {
            return CommonErrorCode.BANK_TIMEOUT;
        }
        if (status >= SERVER_ERRORS_FROM) {
            return CommonErrorCode.BANK_UNAVAILABLE;
        }
        if (status == HttpStatus.FORBIDDEN.value()) {
            return CommonErrorCode.ACCESS_DENIED;
        }
        if (status == HttpStatus.NOT_FOUND.value()) {
            return notFound(operation);
        }
        if (status == HttpStatus.CONFLICT.value()) {
            return conflict(operation);
        }
        if (status == HttpStatus.UNPROCESSABLE_ENTITY.value()) {
            return unprocessable(operation);
        }
        return CommonErrorCode.BANK_REJECTED_REQUEST;
    }

    private static CommonErrorCode notFound(BankOperation operation) {
        return switch (operation) {
            case CLIENT_PROFILE, COUNTERPARTIES, DOCUMENT_LIST, DOCUMENT_CREATE -> CommonErrorCode.CLIENT_NOT_FOUND;
            case ACCOUNT_BALANCE -> CommonErrorCode.ACCOUNT_NOT_FOUND;
            case DOCUMENT_FILL, DOCUMENT_SIGN -> CommonErrorCode.DOCUMENT_NOT_FOUND;
        };
    }

    private static CommonErrorCode conflict(BankOperation operation) {
        return switch (operation) {
            case DOCUMENT_FILL, DOCUMENT_SIGN -> CommonErrorCode.DOCUMENT_STATE_CONFLICT;
            // On creation 409 means our idempotency key was reused with another body: a defect of the adapter.
            case CLIENT_PROFILE, ACCOUNT_BALANCE, COUNTERPARTIES, DOCUMENT_LIST, DOCUMENT_CREATE ->
                    CommonErrorCode.BANK_REJECTED_REQUEST;
        };
    }

    private static CommonErrorCode unprocessable(BankOperation operation) {
        return switch (operation) {
            case DOCUMENT_FILL -> CommonErrorCode.REQUISITE_INVALID;
            case DOCUMENT_SIGN -> CommonErrorCode.SIGNATURE_REJECTED;
            case CLIENT_PROFILE, ACCOUNT_BALANCE, COUNTERPARTIES, DOCUMENT_LIST, DOCUMENT_CREATE ->
                    CommonErrorCode.BANK_REJECTED_REQUEST;
        };
    }

    /** The bank's own explanation shown to the user; the status stands in when the body carried no text. */
    private static String reasonOf(BankErrorResponse response) {
        String message = response.bankMessage();
        return message != null ? message : "HTTP " + response.status();
    }
}
