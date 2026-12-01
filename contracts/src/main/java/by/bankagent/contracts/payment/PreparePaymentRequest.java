package by.bankagent.contracts.payment;

import by.bankagent.contracts.common.Money;
import jakarta.validation.constraints.NotBlank;
import org.jspecify.annotations.Nullable;

/**
 * Prepares a payment from a reference to the source of the recipient's requisites. The request carries
 * no requisites of the recipient: the service reads them from the bank. The two account fields are
 * choices and are accepted only when equal to an option the bank returned.
 *
 * @param chatId                    chat the intent belongs to; a chat has one active intent
 * @param basedOnDocumentId         payment document to repeat; exactly one of this and {@code counterpartyId} is set
 * @param counterpartyId            entry of the client's counterparty directory
 * @param counterpartyAccountChoice chosen recipient account when the bank knows several
 * @param amount                    defaults to the amount of the source document
 * @param purpose                   defaults to the purpose of the source document
 * @param payerAccount              chosen account to debit; defaults to the source document's or the client's only account
 */
public record PreparePaymentRequest(
        @NotBlank String chatId,
        @Nullable Long basedOnDocumentId,
        @Nullable String counterpartyId,
        @Nullable String counterpartyAccountChoice,
        @Nullable Money amount,
        @Nullable String purpose,
        @Nullable String payerAccount) {
}
