package by.bankagent.payment.intent;

import java.util.List;

import by.bankagent.contracts.bankadapter.PaymentRecipient;
import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.payment.RequisiteSource;

/**
 * Everything a payment needs except the currency, which is the currency of the account to debit.
 *
 * @param sources   where each requisite was taken from
 * @param technical requisites copied from the source document, if any
 */
public record AssembledRequisites(
        Money amount,
        String purpose,
        String payerAccount,
        PaymentRecipient recipient,
        List<RequisiteSource> sources,
        TechnicalRequisites technical) {

    public AssembledRequisites {
        sources = List.copyOf(sources);
    }
}
