package by.bankagent.payment.search;

import static by.bankagent.payment.support.PaymentFixture.emptyDraft;
import static by.bankagent.payment.support.PaymentFixture.payment;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import by.bankagent.contracts.bankadapter.Payment;
import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.payment.AppliedPaymentFilters;
import by.bankagent.contracts.payment.PaymentSort;
import by.bankagent.payment.support.Bank;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class SearchCriteriaTest {

    private static final List<PaymentStatus> EXECUTED_AND_ACCEPTED =
            List.of(PaymentStatus.EXECUTED, PaymentStatus.ACCEPTED);
    private static final LocalDate NOV_10 = LocalDate.of(2026, 11, 10);

    @ParameterizedTest
    @EnumSource(PaymentStatus.class)
    void statusFilterPassesOnlyListedStatuses(PaymentStatus status) {
        Payment document = payment(1).status(status).build();

        assertThat(anyPayment().matches(document)).isEqualTo(EXECUTED_AND_ACCEPTED.contains(status));
        assertThat(anyPayment().withAnyStatus().matches(document)).isTrue();
    }

    @Test
    void counterpartyFilterComparesTheRecipientUnp() {
        SearchCriteria toAlfa = criteria(Bank.ALFA.unp(), null, null, null, null, null);

        assertThat(toAlfa.matches(payment(1).to(Bank.ALFA).build())).isTrue();
        assertThat(toAlfa.matches(payment(2).to(Bank.BETA).build())).isFalse();
        assertThat(toAlfa.withAnyStatus().matches(emptyDraft(3).build())).isFalse();
    }

    @Test
    void periodBoundsAreInclusive() {
        SearchCriteria november = criteria(null, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), null, null,
                null);

        assertThat(november.matches(on(LocalDate.of(2026, 10, 31)))).isFalse();
        assertThat(november.matches(on(LocalDate.of(2026, 11, 1)))).isTrue();
        assertThat(november.matches(on(LocalDate.of(2026, 11, 30)))).isTrue();
        assertThat(november.matches(on(LocalDate.of(2026, 12, 1)))).isFalse();
    }

    @Test
    void periodMayBeOpenOnEitherSide() {
        SearchCriteria since = criteria(null, NOV_10, null, null, null, null);
        SearchCriteria until = criteria(null, null, NOV_10, null, null, null);

        assertThat(since.matches(on(NOV_10.minusDays(1)))).isFalse();
        assertThat(since.matches(on(NOV_10))).isTrue();
        assertThat(since.matches(on(NOV_10.plusYears(1)))).isTrue();
        assertThat(until.matches(on(NOV_10.plusDays(1)))).isFalse();
        assertThat(until.matches(on(NOV_10))).isTrue();
        assertThat(until.matches(on(NOV_10.minusYears(1)))).isTrue();
    }

    @Test
    void documentWithoutDatePassesOnlyASearchWithoutPeriod() {
        Payment undated = payment(1).on(null).build();

        assertThat(anyPayment().matches(undated)).isTrue();
        assertThat(criteria(null, NOV_10, null, null, null, null).matches(undated)).isFalse();
        assertThat(criteria(null, null, NOV_10, null, null, null).matches(undated)).isFalse();
    }

    @Test
    void amountBoundsAreInclusive() {
        SearchCriteria range = criteria(null, null, null, "100.00", "200.00", null);

        assertThat(range.matches(of("99.99"))).isFalse();
        assertThat(range.matches(of("100.00"))).isTrue();
        assertThat(range.matches(of("200.00"))).isTrue();
        assertThat(range.matches(of("200.01"))).isFalse();
    }

    @Test
    void amountRangeMayBeOpenOnEitherSide() {
        SearchCriteria from = criteria(null, null, null, "100", null, null);
        SearchCriteria upTo = criteria(null, null, null, null, "100", null);

        assertThat(from.matches(of("99.99"))).isFalse();
        assertThat(from.matches(of("100"))).isTrue();
        assertThat(from.matches(of("100000"))).isTrue();
        assertThat(upTo.matches(of("100.01"))).isFalse();
        assertThat(upTo.matches(of("100"))).isTrue();
        assertThat(upTo.matches(of("0.01"))).isTrue();
    }

    @Test
    void documentWithoutAmountPassesOnlyASearchWithoutAmountBounds() {
        Payment noAmount = payment(1).amount(null).build();

        assertThat(anyPayment().matches(noAmount)).isTrue();
        assertThat(criteria(null, null, null, "1", null, null).matches(noAmount)).isFalse();
        assertThat(criteria(null, null, null, null, "1", null).matches(noAmount)).isFalse();
    }

    @Test
    void purposeFilterIsACaseInsensitiveSubstring() {
        SearchCriteria rent = criteria(null, null, null, null, null, "аренд");

        assertThat(rent.matches(payment(1).purpose("Арендная плата за ноябрь").build())).isTrue();
        assertThat(rent.matches(payment(2).purpose("Плата за АРЕНДУ склада").build())).isTrue();
        assertThat(rent.matches(payment(3).purpose("Оплата услуг связи").build())).isFalse();
        assertThat(rent.matches(payment(4).purpose(null).build())).isFalse();
        assertThat(anyPayment().matches(payment(4).purpose(null).build())).isTrue();
    }

    @Test
    void everyFilterMustPass() {
        SearchCriteria strict = criteria(Bank.ALFA.unp(), NOV_10, NOV_10, "1450", "1450", "договор");

        assertThat(strict.matches(payment(1).build())).isTrue();
        assertThat(strict.matches(payment(1).to(Bank.BETA).build())).isFalse();
        assertThat(strict.matches(payment(1).on(NOV_10.plusDays(1)).build())).isFalse();
        assertThat(strict.matches(payment(1).amount("1450.01").build())).isFalse();
        assertThat(strict.matches(payment(1).purpose("Аренда").build())).isFalse();
        assertThat(strict.matches(payment(1).status(PaymentStatus.REJECTED).build())).isFalse();
    }

    @Test
    void newestFirstIsTheDateDescendingOrderWithUndatedLast() {
        Payment older = payment(1).on(NOV_10.minusDays(5)).build();
        Payment newer = payment(2).on(NOV_10).build();
        Payment sameDayLaterDocument = payment(3).on(NOV_10).build();
        Payment undated = payment(4).on(null).build();

        assertThat(sorted(PaymentSort.DATE_DESC).select(List.of(undated, older, newer, sameDayLaterDocument)))
                .extracting(Payment::documentId).containsExactly(3L, 2L, 1L, 4L);
        assertThat(sorted(PaymentSort.DATE_ASC).select(List.of(undated, sameDayLaterDocument, newer, older)))
                .extracting(Payment::documentId).containsExactly(1L, 2L, 3L, 4L);
    }

    @Test
    void amountOrderPutsDocumentsWithoutAmountLastAndNewerFirstAmongEqual() {
        Payment small = payment(1).amount("10.00").on(NOV_10).build();
        Payment big = payment(2).amount("900.00").on(NOV_10.minusDays(9)).build();
        Payment bigNewer = payment(3).amount("900").on(NOV_10).build();
        Payment noAmount = payment(4).amount(null).build();
        List<Payment> documents = List.of(noAmount, small, big, bigNewer);

        assertThat(sorted(PaymentSort.AMOUNT_DESC).select(documents))
                .extracting(Payment::documentId).containsExactly(3L, 2L, 1L, 4L);
        assertThat(sorted(PaymentSort.AMOUNT_ASC).select(documents))
                .extracting(Payment::documentId).containsExactly(1L, 3L, 2L, 4L);
    }

    @Test
    void selectionKeepsOnlyMatchesAndIgnoresTheLimit() {
        SearchCriteria toAlfa = new SearchCriteria(Bank.ALFA.unp(), "ООО Альфа", null, null, null, null, null,
                EXECUTED_AND_ACCEPTED, PaymentSort.DATE_DESC, 1);

        assertThat(toAlfa.select(List.of(payment(1).build(), payment(2).to(Bank.BETA).build(), payment(3).build())))
                .extracting(Payment::documentId).containsExactly(3L, 1L);
    }

    @Test
    void relaxedCriteriaDropOnlyTheirOwnFilters() {
        SearchCriteria strict = criteria(Bank.ALFA.unp(), NOV_10, NOV_10.plusDays(1), "1", "2", "аренда");

        assertThat(strict.hasPeriod()).isTrue();
        assertThat(strict.hasAmountOrPurpose()).isTrue();
        assertThat(strict.withoutPeriod()).isEqualTo(criteria(Bank.ALFA.unp(), null, null, "1", "2", "аренда"));
        assertThat(strict.withoutPeriod().hasPeriod()).isFalse();
        assertThat(strict.withoutAmountAndPurpose())
                .isEqualTo(criteria(Bank.ALFA.unp(), NOV_10, NOV_10.plusDays(1), null, null, null));
        assertThat(strict.withoutAmountAndPurpose().hasAmountOrPurpose()).isFalse();
        assertThat(strict.withAnyStatus().statuses()).containsExactly(PaymentStatus.values());
        assertThat(strict.withAnyStatus().withoutPeriod().withoutAmountAndPurpose().counterpartyUnp())
                .isEqualTo(Bank.ALFA.unp());
    }

    @Test
    void eachSingleBoundCountsAsAFilter() {
        assertThat(anyPayment().hasPeriod()).isFalse();
        assertThat(anyPayment().hasAmountOrPurpose()).isFalse();
        assertThat(criteria(null, NOV_10, null, null, null, null).hasPeriod()).isTrue();
        assertThat(criteria(null, null, NOV_10, null, null, null).hasPeriod()).isTrue();
        assertThat(criteria(null, null, null, "1", null, null).hasAmountOrPurpose()).isTrue();
        assertThat(criteria(null, null, null, null, "1", null).hasAmountOrPurpose()).isTrue();
        assertThat(criteria(null, null, null, null, null, "аренда").hasAmountOrPurpose()).isTrue();
    }

    @Test
    void appliedFiltersRepeatTheCriteria() {
        SearchCriteria strict = new SearchCriteria(Bank.ALFA.unp(), "ООО Альфа", NOV_10, NOV_10.plusDays(1),
                Money.parse("1"), Money.parse("2"), "аренда", EXECUTED_AND_ACCEPTED, PaymentSort.AMOUNT_ASC, 7);

        assertThat(strict.toAppliedFilters()).isEqualTo(new AppliedPaymentFilters(Bank.ALFA.unp(), "ООО Альфа",
                NOV_10, NOV_10.plusDays(1), Money.parse("1"), Money.parse("2"), "аренда", EXECUTED_AND_ACCEPTED,
                PaymentSort.AMOUNT_ASC, 7));
    }

    private static SearchCriteria anyPayment() {
        return criteria(null, null, null, null, null, null);
    }

    private static SearchCriteria sorted(PaymentSort sort) {
        return new SearchCriteria(null, null, null, null, null, null, null, EXECUTED_AND_ACCEPTED, sort, 20);
    }

    private static SearchCriteria criteria(
            @Nullable String unp, @Nullable LocalDate from, @Nullable LocalDate to, @Nullable String amountFrom,
            @Nullable String amountTo, @Nullable String purpose) {
        return new SearchCriteria(unp, null, from, to, amountFrom == null ? null : Money.parse(amountFrom),
                amountTo == null ? null : Money.parse(amountTo), purpose, EXECUTED_AND_ACCEPTED, PaymentSort.DATE_DESC,
                20);
    }

    private static Payment on(LocalDate date) {
        return payment(1).on(date).build();
    }

    private static Payment of(String amount) {
        return payment(1).amount(amount).build();
    }
}
