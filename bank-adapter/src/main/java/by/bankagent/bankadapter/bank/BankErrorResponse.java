package by.bankagent.bankadapter.bank;

import org.jspecify.annotations.Nullable;

/**
 * An error status answered by the bank, with whatever its body said in either of the two formats.
 */
final class BankErrorResponse extends RuntimeException {

    private final int status;
    private final @Nullable String bankCode;
    private final @Nullable String bankMessage;

    /**
     * @param bankCode    {@code error.code} of the balance method's format; null in the common format
     * @param bankMessage text of the error; null when the body carried none
     */
    BankErrorResponse(int status, @Nullable String bankCode, @Nullable String bankMessage) {
        super("Bank answered HTTP " + status);
        this.status = status;
        this.bankCode = bankCode;
        this.bankMessage = bankMessage;
    }

    int status() {
        return status;
    }

    @Nullable String bankCode() {
        return bankCode;
    }

    @Nullable String bankMessage() {
        return bankMessage;
    }
}
