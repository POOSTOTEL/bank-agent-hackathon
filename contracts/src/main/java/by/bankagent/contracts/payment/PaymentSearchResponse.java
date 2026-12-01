package by.bankagent.contracts.payment;

import java.util.List;

import by.bankagent.contracts.bankadapter.Payment;
import by.bankagent.contracts.common.SourceRef;
import by.bankagent.contracts.common.Suggestion;

/**
 * @param payments     matches in the requested order, at most {@code filters.limit}
 * @param totalMatched number of matches before {@code limit} was applied
 * @param sources      one entry per returned payment: bank API method, document id, bank reference
 * @param suggestions  alternatives; filled when {@code payments} is empty
 */
public record PaymentSearchResponse(
        List<Payment> payments,
        int totalMatched,
        AppliedPaymentFilters filters,
        List<SourceRef> sources,
        List<Suggestion> suggestions) {

    public PaymentSearchResponse {
        payments = List.copyOf(payments);
        sources = List.copyOf(sources);
        suggestions = List.copyOf(suggestions);
    }
}
