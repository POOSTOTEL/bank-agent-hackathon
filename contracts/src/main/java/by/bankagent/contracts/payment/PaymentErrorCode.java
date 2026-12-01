package by.bankagent.contracts.payment;

import by.bankagent.contracts.common.ErrorCode;

/** Error codes of {@code payment-processor} that its callers branch on; texts live in the service's bundles. */
public enum PaymentErrorCode implements ErrorCode {
    /** Neither or both of {@code basedOnDocumentId} and {@code counterpartyId} are given. */
    PAYMENT_SOURCE_INVALID(422),
    /** The amount is not positive or has more than two fraction digits. */
    PAYMENT_AMOUNT_INVALID(422),
    /** The source does not provide an amount or a purpose and the request does not either. */
    PAYMENT_DETAILS_MISSING(422),
    /** A choice between bank-provided options is needed; the intent is not created. */
    PAYMENT_CLARIFICATION_REQUIRED(422),
    /** The counterparty is not in the client's directory. */
    COUNTERPARTY_NOT_FOUND(404),
    /** A search query matches several counterparties equally well. */
    COUNTERPARTY_AMBIGUOUS(422),
    INTENT_NOT_FOUND(404),
    INTENT_EXPIRED(409),
    /** The intent is already cancelled, failed, or confirmed with different data. */
    INTENT_ALREADY_FINAL(409),
    /** The requisites hash sent by the UI differs from the stored snapshot. */
    REQUISITES_MISMATCH(409),
    OTP_INVALID(422);

    private final int httpStatus;

    PaymentErrorCode(int httpStatus) {
        this.httpStatus = httpStatus;
    }

    @Override
    public String code() {
        return name();
    }

    @Override
    public int httpStatus() {
        return httpStatus;
    }

    @Override
    public boolean retryable() {
        return false;
    }
}
