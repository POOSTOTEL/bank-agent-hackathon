package by.bankagent.contracts.payment;

import by.bankagent.contracts.common.Money;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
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
 * @param currency                  ISO 4217 code the user explicitly asked to pay in, for example {@code USD}: only an
 *                                  account in this currency is debited and nothing is converted. Null when the user
 *                                  named no currency: the payment is then in the currency of the debited account
 * @param turnId                    dialog turn the request is made in: a turn prepares at most one payment, and a repeat
 *                                  of the same request in the same turn returns the intent already prepared. Null for
 *                                  a call made outside a dialog turn
 */
public record PreparePaymentRequest(
        @NotBlank String chatId,
        @Nullable Long basedOnDocumentId,
        @Nullable String counterpartyId,
        @Nullable String counterpartyAccountChoice,
        @Nullable Money amount,
        @Nullable String purpose,
        @Nullable String payerAccount,
        @Nullable @Pattern(regexp = PreparePaymentRequest.CURRENCY_CODE) String currency,
        @Nullable @Pattern(regexp = PreparePaymentRequest.TURN_ID) String turnId) {

    /** Shape of {@link #currency()}: an ISO 4217 alphabetic code in upper case. */
    public static final String CURRENCY_CODE = "[A-Z]{3}";
    /** Shape of {@link #turnId()}: a dialog identifier that can be logged and journalled. */
    public static final String TURN_ID = "[A-Za-z0-9._:-]{1,64}";
}
