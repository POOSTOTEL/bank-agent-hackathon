package by.bankagent.contracts.payment;

import java.util.List;

/**
 * A choice the user has to make before a payment can be prepared.
 *
 * @param parameter field of {@link PreparePaymentRequest} to repeat the request with:
 *                  {@code counterpartyAccountChoice} or {@code payerAccount}
 * @param options   the values the bank returned; nothing else is accepted
 */
public record PaymentClarification(ClarificationKind kind, String parameter, List<ClarificationOption> options) {

    public PaymentClarification {
        options = List.copyOf(options);
    }
}
