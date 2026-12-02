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
    /**
     * The user named a currency no eligible account of the client is in. Nothing is converted and no draft
     * is created; the problem carries {@code currency} and {@code accountCurrencies}.
     */
    PAYMENT_CURRENCY_UNAVAILABLE(422),
    /**
     * A repeated document's amount is in another currency than the account the payment is debited from: the number
     * is not reused, the caller has to state the amount. The problem carries {@code documentCurrency},
     * {@code currency} and {@code missing} ({@code [AMOUNT]}).
     */
    PAYMENT_AMOUNT_IN_OTHER_CURRENCY(422),
    /**
     * This dialog turn has already prepared a different payment: a turn prepares at most one. Refused before
     * anything is asked from the bank; the problem carries {@code intentId} of the payment prepared in the turn.
     */
    PAYMENT_ALREADY_PREPARED_IN_TURN(409),
    /**
     * The recipient is the client itself (its UNP or one of its accounts): a transfer between own accounts is
     * a separate bank operation the assistant does not offer.
     */
    OWN_ACCOUNT_TRANSFER_UNAVAILABLE(422),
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
