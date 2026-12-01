package by.bankagent.contracts.bankadapter;

import java.time.Instant;
import java.time.LocalDate;

import by.bankagent.contracts.common.Money;
import org.jspecify.annotations.Nullable;

/**
 * A bank payment document with its EAV attributes typed. Requisites are nullable because a draft
 * may have any of them unfilled.
 *
 * @param statusDescription bank's comment on the status: a rejection reason or the list of unfilled requisites
 * @param currency          ISO 4217 alphabetic code, for example {@code BYN}
 * @param reference         reference of the entry in the bank's core system, for example {@code IFT0000020095192}
 * @param receivedAt        when the bank received the signed document
 * @param favorite          the document is marked as a template
 * @param createdByUserId   bank user that created the document
 */
public record Payment(
        long documentId,
        PaymentStatus status,
        @Nullable String statusDescription,
        @Nullable LocalDate documentDate,
        @Nullable String documentNumber,
        @Nullable Money amount,
        @Nullable String currency,
        @Nullable String purpose,
        @Nullable String payerAccount,
        @Nullable String payerUnp,
        @Nullable String recipientName,
        @Nullable String recipientUnp,
        @Nullable String recipientAccount,
        @Nullable String recipientBankName,
        @Nullable String recipientBankBic,
        @Nullable String recipientBankCountryCode,
        @Nullable String paymentType,
        @Nullable String paymentUrgency,
        @Nullable String chargesType,
        @Nullable String reference,
        @Nullable Instant receivedAt,
        @Nullable Instant executedAt,
        boolean favorite,
        long createdByUserId) {
}
