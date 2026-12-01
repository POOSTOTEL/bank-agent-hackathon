package by.bankagent.payment.intent;

import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.platform.context.CallContext;
import by.bankagent.platform.error.ApiException;

/** The bank user a draft is created and signed for; it travels in the header {@code X-User-Id}. */
final class BankUser {

    private BankUser() {
    }

    /**
     * Refuses a call without the bank user before any bank operation starts: {@code bank-adapter}
     * would reject it later, after a draft had been created or a signature attempt spent.
     */
    static void requirePresent() {
        if (CallContext.userId().isEmpty()) {
            throw new ApiException(CommonErrorCode.MALFORMED_REQUEST);
        }
    }
}
