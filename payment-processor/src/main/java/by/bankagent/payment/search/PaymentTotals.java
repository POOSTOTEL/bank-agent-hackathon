package by.bankagent.payment.search;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import by.bankagent.contracts.bankadapter.Payment;
import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.payment.CurrencyPaymentSummary;
import by.bankagent.contracts.payment.PaymentSummaryCoverage;

/**
 * Count, sum and average per currency over the payments matching a search. Amounts are added as
 * {@link BigDecimal}, exactly; only the average is rounded, half up to kopecks. At most {@code criteria.limit()}
 * matches are added up, the newest first; the coverage reports anything left out.
 */
record PaymentTotals(List<CurrencyPaymentSummary> currencies, PaymentSummaryCoverage coverage) {

    private static final int AVERAGE_SCALE = 2;

    PaymentTotals {
        currencies = List.copyOf(currencies);
    }

    static PaymentTotals of(SearchCriteria criteria, List<Payment> clientPayments) {
        List<Payment> matched = criteria.select(clientPayments);
        Map<String, Sum> byCurrency = new TreeMap<>();
        int withoutAmount = 0;
        for (Payment payment : matched.subList(0, Math.min(matched.size(), criteria.limit()))) {
            if (payment.amount() == null || payment.currency() == null || payment.currency().isBlank()) {
                withoutAmount++;
            } else {
                byCurrency.computeIfAbsent(payment.currency().strip(), currency -> new Sum())
                        .add(payment.amount().amount());
            }
        }
        List<CurrencyPaymentSummary> currencies = byCurrency.entrySet().stream()
                .map(entry -> entry.getValue().summary(entry.getKey()))
                .toList();
        int summarized = currencies.stream().mapToInt(CurrencyPaymentSummary::count).sum();
        return new PaymentTotals(currencies, new PaymentSummaryCoverage(
                summarized == matched.size(), clientPayments.size(), matched.size(), summarized, withoutAmount,
                criteria.limit()));
    }

    private static final class Sum {

        private int count;
        private BigDecimal total = BigDecimal.ZERO;

        void add(BigDecimal amount) {
            count++;
            total = total.add(amount);
        }

        CurrencyPaymentSummary summary(String currency) {
            BigDecimal average = total.divide(BigDecimal.valueOf(count), AVERAGE_SCALE, RoundingMode.HALF_UP);
            return new CurrencyPaymentSummary(currency, count, new Money(total), new Money(average));
        }
    }
}
