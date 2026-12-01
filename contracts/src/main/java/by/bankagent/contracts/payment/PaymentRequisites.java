package by.bankagent.contracts.payment;

import by.bankagent.contracts.bankadapter.PaymentRecipient;
import by.bankagent.contracts.common.Money;

/**
 * Snapshot of what the user confirms; its hash is {@link PaymentIntent#requisitesHash()}.
 *
 * @param currency ISO 4217 alphabetic code, for example {@code BYN}
 */
public record PaymentRequisites(
        Money amount,
        String currency,
        String purpose,
        String payerAccount,
        PaymentRecipient recipient) {
}
