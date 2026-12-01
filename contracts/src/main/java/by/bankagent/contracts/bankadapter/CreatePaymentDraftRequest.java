package by.bankagent.contracts.bankadapter;

import by.bankagent.contracts.common.Money;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;

/**
 * Creates a bank draft and fills it in one call. Requires the headers {@code X-Idempotency-Key} and
 * {@code X-User-Id} (the bank user recorded as the creator). The nullable technical requisites are
 * taken from the adapter settings when absent; the document number is generated.
 */
public record CreatePaymentDraftRequest(
        @NotBlank String payerAccount,
        @NotNull Money amount,
        @NotBlank String purpose,
        @NotNull @Valid PaymentRecipient recipient,
        @Nullable String recipientBankCountryCode,
        @Nullable String documentNumber,
        @Nullable String paymentType,
        @Nullable String paymentUrgency,
        @Nullable String chargesType) {
}
