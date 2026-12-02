package by.bankagent.payment.search;

import static by.bankagent.payment.support.PaymentFixture.emptyDraft;
import static by.bankagent.payment.support.PaymentFixture.payment;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;

import by.bankagent.contracts.bankadapter.Payment;
import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.payment.CurrencyPaymentSummary;
import by.bankagent.contracts.payment.PaymentSort;
import by.bankagent.contracts.payment.PaymentSummaryCoverage;
import org.junit.jupiter.api.Test;

class PaymentTotalsTest {

    private static final List<PaymentStatus> EXECUTED = List.of(PaymentStatus.EXECUTED);

    @Test
    void sumsExactlyAndSeparatelyPerCurrencyOrderedByCode() {
        PaymentTotals totals = PaymentTotals.of(criteria(EXECUTED, 100), List.of(
                payment(1).amount("0.10").build(),
                payment(2).amount("0.20").build(),
                payment(3).amount("100.00").currency("USD").build(),
                payment(4).amount("250.50").currency("EUR").build(),
                payment(5).amount("1000000000000.01").build()));

        assertThat(totals.currencies()).containsExactly(
                summary("BYN", 3, "1000000000000.31", "333333333333.44"),
                summary("EUR", 1, "250.50", "250.50"),
                summary("USD", 1, "100.00", "100.00"));
        assertThat(totals.coverage()).isEqualTo(new PaymentSummaryCoverage(true, 5, 5, 5, 0, 100));
    }

    @Test
    void averageIsRoundedHalfUpToKopecks() {
        assertThat(PaymentTotals.of(criteria(EXECUTED, 100), List.of(
                payment(1).amount("0.01").build(), payment(2).amount("0.02").build())).currencies())
                .containsExactly(summary("BYN", 2, "0.03", "0.02"));
        assertThat(PaymentTotals.of(criteria(EXECUTED, 100), List.of(
                payment(1).amount("10.00").build(), payment(2).amount("10.00").build(),
                payment(3).amount("10.01").build())).currencies())
                .containsExactly(summary("BYN", 3, "30.01", "10.00"));
    }

    @Test
    void countsOnlyTheRequestedStatuses() {
        List<Payment> documents = List.of(
                payment(1).amount("100.00").build(),
                payment(2).amount("200.00").status(PaymentStatus.REJECTED).build(),
                payment(3).amount("300.00").status(PaymentStatus.ACCEPTED).build());

        assertThat(PaymentTotals.of(criteria(EXECUTED, 100), documents).currencies())
                .containsExactly(summary("BYN", 1, "100.00", "100.00"));
        assertThat(PaymentTotals.of(criteria(List.of(PaymentStatus.EXECUTED, PaymentStatus.REJECTED), 100), documents)
                .currencies())
                .containsExactly(summary("BYN", 2, "300.00", "150.00"));
    }

    @Test
    void emptySetHasNoCurrenciesAndIsFullyCovered() {
        PaymentTotals totals = PaymentTotals.of(criteria(EXECUTED, 100),
                List.of(payment(1).status(PaymentStatus.REJECTED).build()));

        assertThat(totals.currencies()).isEmpty();
        assertThat(totals.coverage()).isEqualTo(new PaymentSummaryCoverage(true, 1, 0, 0, 0, 100));
    }

    @Test
    void documentsWithoutAmountOrCurrencyAreLeftOutAndTheTotalsSaySo() {
        PaymentTotals totals = PaymentTotals.of(criteria(List.of(PaymentStatus.EXECUTED, PaymentStatus.DRAFT), 100),
                List.of(payment(1).amount("100.00").build(), emptyDraft(2).build(),
                        payment(3).amount("5.00").currency(null).build()));

        assertThat(totals.currencies()).containsExactly(summary("BYN", 1, "100.00", "100.00"));
        assertThat(totals.coverage()).isEqualTo(new PaymentSummaryCoverage(false, 3, 3, 1, 2, 100));
    }

    @Test
    void beyondTheLimitOnlyTheNewestAreAddedUpAndTheTotalsAreIncomplete() {
        List<Payment> documents = IntStream.rangeClosed(1, 5)
                .mapToObj(day -> payment(day).on(LocalDate.of(2026, 11, day)).amount(day + ".00").build())
                .toList();

        PaymentTotals totals = PaymentTotals.of(criteria(EXECUTED, 3), documents);

        assertThat(totals.currencies()).containsExactly(summary("BYN", 3, "12.00", "4.00"));
        assertThat(totals.coverage()).isEqualTo(new PaymentSummaryCoverage(false, 5, 5, 3, 0, 3));
    }

    private static SearchCriteria criteria(List<PaymentStatus> statuses, int limit) {
        return new SearchCriteria(null, null, null, null, null, null, null, statuses, PaymentSort.DATE_DESC, limit);
    }

    private static CurrencyPaymentSummary summary(String currency, int count, String total, String average) {
        return new CurrencyPaymentSummary(currency, count, Money.parse(total), Money.parse(average));
    }
}
