package by.bankagent.contracts.bankadapter;

import jakarta.validation.constraints.NotBlank;

/** Complete requisites of a payment recipient, as read from the bank. */
public record PaymentRecipient(
        @NotBlank String name,
        @NotBlank String unp,
        @NotBlank String account,
        @NotBlank String bankName,
        @NotBlank String bankBic) {
}
