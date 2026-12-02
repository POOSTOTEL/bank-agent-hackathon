package by.bankagent.contracts.agent.tool;

import by.bankagent.contracts.common.Money;
import org.jspecify.annotations.Nullable;

/**
 * Arguments of {@code prepare_payment}. The model passes a reference to the source of the recipient's
 * requisites, never the requisites themselves: name, UNP, bank and BIC are read from the bank.
 *
 * @param basedOnDocumentId         payment document to repeat; exactly one of this and {@code counterpartyId} is set
 * @param counterpartyId            entry of the counterparty directory, as returned by {@code find_counterparties}
 * @param counterpartyAccountChoice the user's choice among the recipient accounts offered by a previous call
 * @param amount                    omitted to repeat the amount of the source document
 * @param purpose                   omitted to repeat the purpose of the source document
 * @param payerAccount              the user's choice among the client's own accounts
 * @param currency                  ISO 4217 code of the currency the user explicitly named; omitted when none was named
 */
public record PreparePaymentParams(
        @Nullable Long basedOnDocumentId,
        @Nullable String counterpartyId,
        @Nullable String counterpartyAccountChoice,
        @Nullable Money amount,
        @Nullable String purpose,
        @Nullable String payerAccount,
        @Nullable String currency) {
}
