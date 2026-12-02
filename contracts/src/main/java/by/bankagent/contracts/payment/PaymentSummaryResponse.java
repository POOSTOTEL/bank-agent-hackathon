package by.bankagent.contracts.payment;

import java.util.List;

import by.bankagent.contracts.common.SourceRef;
import by.bankagent.contracts.common.Suggestion;

/**
 * Count, sum and average of the payments matching a {@link PaymentSummaryRequest}, computed by the service over
 * the whole matching set, never over a page of it.
 *
 * @param currencies  one entry per currency, ordered by currency code; empty when nothing matched
 * @param filters     the filters the service actually used, defaults included
 * @param coverage    how much of the matching set the totals cover
 * @param sources     the bank's list of payment documents the totals were computed from
 * @param suggestions alternatives; filled when nothing matched
 */
public record PaymentSummaryResponse(
        List<CurrencyPaymentSummary> currencies,
        PaymentSummaryFilters filters,
        PaymentSummaryCoverage coverage,
        List<SourceRef> sources,
        List<Suggestion> suggestions) {

    public PaymentSummaryResponse {
        currencies = List.copyOf(currencies);
        sources = List.copyOf(sources);
        suggestions = List.copyOf(suggestions);
    }
}
