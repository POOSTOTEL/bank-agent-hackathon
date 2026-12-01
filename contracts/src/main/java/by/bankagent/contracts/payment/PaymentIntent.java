package by.bankagent.contracts.payment;

import java.time.Instant;
import java.util.List;

import by.bankagent.contracts.bankadapter.PaymentStatus;
import org.jspecify.annotations.Nullable;

/**
 * A prepared payment waiting for (or past) the user's confirmation.
 *
 * @param closeReason      set for {@code CANCELLED}, {@code EXPIRED} and {@code FAILED}
 * @param requisitesHash   hash of {@code requisites}; the UI sends it back with the OTP
 * @param requisiteSources where each requisite was taken from
 * @param documentId       bank draft created for this intent
 * @param documentStatus   status of that document as last returned by the bank
 * @param bankReference    reference assigned by the bank after the signature
 * @param otpAttemptsLeft  wrong codes still allowed before the intent fails
 * @param closedAt         when the intent reached a final status
 */
public record PaymentIntent(
        String intentId,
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

    public PaymentIntent {
        requisiteSources = List.copyOf(requisiteSources);
        warnings = List.copyOf(warnings);
    }
}
