package by.bankagent.payment.intent;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.payment.PaymentErrorCode;
import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.contracts.payment.PaymentIntentCloseReason;
import by.bankagent.contracts.payment.PaymentIntentStatus;
import by.bankagent.contracts.payment.PaymentRequisites;
import by.bankagent.contracts.payment.PaymentWarning;
import by.bankagent.contracts.payment.RequisiteSource;
import by.bankagent.platform.error.ApiException;
import org.jspecify.annotations.Nullable;

/**
 * A prepared payment and the state of its confirmation. The only non-final status is
 * {@code AWAITING_CONFIRMATION}; every method that changes the status refuses to leave a final one.
 *
 * @param requisites      snapshot of what the user was shown; never changes after the intent is created
 * @param documentStatus  status of the bank draft as the bank last returned it
 * @param otpAttemptsLeft wrong codes still allowed before the intent fails
 */
public record Intent(
        UUID id,
        long clientId,
        String chatId,
        PaymentIntentStatus status,
        @Nullable PaymentIntentCloseReason closeReason,
        PaymentRequisites requisites,
        String requisitesHash,
        List<RequisiteSource> requisiteSources,
        List<PaymentWarning> warnings,
        long documentId,
        PaymentStatus documentStatus,
        @Nullable String bankReference,
        int otpAttemptsLeft,
        Instant createdAt,
        Instant expiresAt,
        @Nullable Instant closedAt) {

    public Intent {
        requisiteSources = List.copyOf(requisiteSources);
        warnings = List.copyOf(warnings);
    }

    public static Intent awaitingConfirmation(
            UUID id,
            long clientId,
            String chatId,
            PaymentRequisites requisites,
            List<RequisiteSource> requisiteSources,
            List<PaymentWarning> warnings,
            BankDraft draft,
            int otpAttempts,
            Instant createdAt,
            Duration timeToLive) {
        return new Intent(id, clientId, chatId, PaymentIntentStatus.AWAITING_CONFIRMATION, null, requisites,
                RequisitesHash.of(requisites), requisiteSources, warnings, draft.documentId(), draft.status(), null,
                otpAttempts, createdAt, createdAt.plus(timeToLive), null);
    }

    public boolean isAwaitingConfirmation() {
        return status == PaymentIntentStatus.AWAITING_CONFIRMATION;
    }

    /** The confirmation deadline has passed and nobody has closed the intent yet. */
    public boolean isOverdue(Instant now) {
        return isAwaitingConfirmation() && !now.isBefore(expiresAt);
    }

    /** A repeated confirmation of this kind returns the stored result instead of signing again. */
    public boolean isConfirmedWith(String shownRequisitesHash) {
        return status == PaymentIntentStatus.CONFIRMED && requisitesHash.equals(shownRequisitesHash);
    }

    /**
     * Checks everything that must hold before the document is signed.
     *
     * @param shownRequisitesHash hash of the requisites the user saw when entering the code
     */
    public void requireConfirmable(Instant now, String shownRequisitesHash) {
        requireAwaitingConfirmation();
        if (isOverdue(now)) {
            throw new ApiException(PaymentErrorCode.INTENT_EXPIRED);
        }
        if (!requisitesHash.equals(shownRequisitesHash)) {
            throw new ApiException(PaymentErrorCode.REQUISITES_MISMATCH);
        }
    }

    /** The bank accepted the signature. The deadline is not checked: a signed document cannot be unsigned. */
    public Intent confirm(PaymentStatus signedDocumentStatus, @Nullable String reference, Instant at) {
        requireAwaitingConfirmation();
        return new Intent(id, clientId, chatId, PaymentIntentStatus.CONFIRMED, null, requisites, requisitesHash,
                requisiteSources, warnings, documentId, signedDocumentStatus, reference, otpAttemptsLeft, createdAt,
                expiresAt, at);
    }

    public Intent cancelByUser(Instant at) {
        return close(PaymentIntentStatus.CANCELLED, PaymentIntentCloseReason.USER_CANCELLED, otpAttemptsLeft, at);
    }

    /** A newer intent was prepared in the same chat. */
    public Intent supersede(Instant at) {
        return close(PaymentIntentStatus.CANCELLED, PaymentIntentCloseReason.SUPERSEDED, otpAttemptsLeft, at);
    }

    public Intent expire(Instant at) {
        requireAwaitingConfirmation();
        if (!isOverdue(at)) {
            throw new IllegalStateException("Intent " + id + " expires at " + expiresAt + ", not at " + at);
        }
        return close(PaymentIntentStatus.EXPIRED, PaymentIntentCloseReason.CONFIRMATION_TIMEOUT, otpAttemptsLeft, at);
    }

    /** The bank refused the code: one attempt is spent, and the intent fails when none is left. */
    public Intent registerWrongOtp(Instant at) {
        requireAwaitingConfirmation();
        int attemptsLeft = otpAttemptsLeft - 1;
        if (attemptsLeft > 0) {
            return new Intent(id, clientId, chatId, status, null, requisites, requisitesHash, requisiteSources, warnings,
                    documentId, documentStatus, bankReference, attemptsLeft, createdAt, expiresAt, null);
        }
        return close(PaymentIntentStatus.FAILED, PaymentIntentCloseReason.OTP_ATTEMPTS_EXHAUSTED, 0, at);
    }

    /** The bank refused to sign the document for a reason that repeating the request will not fix. */
    public Intent rejectByBank(Instant at) {
        return close(PaymentIntentStatus.FAILED, PaymentIntentCloseReason.BANK_REJECTED, otpAttemptsLeft, at);
    }

    public PaymentIntent toContract() {
        return new PaymentIntent(id.toString(), clientId, chatId, status, closeReason, requisites, requisitesHash,
                requisiteSources, warnings, documentId, documentStatus, bankReference, otpAttemptsLeft, createdAt,
                expiresAt, closedAt);
    }

    private Intent close(PaymentIntentStatus finalStatus, PaymentIntentCloseReason reason, int attemptsLeft, Instant at) {
        requireAwaitingConfirmation();
        return new Intent(id, clientId, chatId, finalStatus, reason, requisites, requisitesHash, requisiteSources,
                warnings, documentId, documentStatus, bankReference, attemptsLeft, createdAt, expiresAt, at);
    }

    private void requireAwaitingConfirmation() {
        switch (status) {
            case AWAITING_CONFIRMATION -> {
            }
            case EXPIRED -> throw new ApiException(PaymentErrorCode.INTENT_EXPIRED);
            case CONFIRMED, CANCELLED, FAILED -> throw new ApiException(PaymentErrorCode.INTENT_ALREADY_FINAL);
        }
    }
}
