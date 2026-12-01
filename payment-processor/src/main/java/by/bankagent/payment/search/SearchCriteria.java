package by.bankagent.payment.search;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import by.bankagent.contracts.bankadapter.Payment;
import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.payment.AppliedPaymentFilters;
import by.bankagent.contracts.payment.PaymentSort;
import org.jspecify.annotations.Nullable;

/**
 * Filters and order of one search, defaults applied. All bounds are inclusive. A payment that lacks the
 * requisite a filter looks at (a draft without a date or an amount) does not pass that filter.
 *
 * @param counterpartyUnp UNP the counterparty of the request was resolved to; null when the search is not by counterparty
 */
record SearchCriteria(
        @Nullable String counterpartyUnp,
        @Nullable String counterpartyName,
        @Nullable LocalDate dateFrom,
        @Nullable LocalDate dateTo,
        @Nullable Money amountFrom,
        @Nullable Money amountTo,
        @Nullable String purposeContains,
        List<PaymentStatus> statuses,
        PaymentSort sort,
        int limit) {

    private static final Comparator<Payment> NEWEST_FIRST = Comparator
            .comparing(Payment::documentDate, Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing(Payment::documentId, Comparator.reverseOrder());
    private static final Comparator<Payment> OLDEST_FIRST = Comparator
            .comparing(Payment::documentDate, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(Payment::documentId);

    SearchCriteria {
        statuses = List.copyOf(statuses);
    }

    /** Matching payments in the requested order, not yet cut to {@code limit}. */
    List<Payment> select(List<Payment> payments) {
        return payments.stream().filter(this::matches).sorted(order()).toList();
    }

    boolean matches(Payment payment) {
        return statuses.contains(payment.status())
                && (counterpartyUnp == null || counterpartyUnp.equals(payment.recipientUnp()))
                && inPeriod(payment.documentDate())
                && inAmountRange(payment.amount())
                && hasPurpose(payment.purpose());
    }

    boolean hasPeriod() {
        return dateFrom != null || dateTo != null;
    }

    boolean hasAmountOrPurpose() {
        return amountFrom != null || amountTo != null || purposeContains != null;
    }

    SearchCriteria withoutPeriod() {
        return new SearchCriteria(counterpartyUnp, counterpartyName, null, null, amountFrom, amountTo, purposeContains,
                statuses, sort, limit);
    }

    SearchCriteria withoutAmountAndPurpose() {
        return new SearchCriteria(counterpartyUnp, counterpartyName, dateFrom, dateTo, null, null, null, statuses, sort,
                limit);
    }

    SearchCriteria withAnyStatus() {
        return new SearchCriteria(counterpartyUnp, counterpartyName, dateFrom, dateTo, amountFrom, amountTo,
                purposeContains, Arrays.asList(PaymentStatus.values()), sort, limit);
    }

    AppliedPaymentFilters toAppliedFilters() {
        return new AppliedPaymentFilters(counterpartyUnp, counterpartyName, dateFrom, dateTo, amountFrom, amountTo,
                purposeContains, statuses, sort, limit);
    }

    private boolean inPeriod(@Nullable LocalDate date) {
        if (!hasPeriod()) {
            return true;
        }
        return date != null
                && (dateFrom == null || !date.isBefore(dateFrom))
                && (dateTo == null || !date.isAfter(dateTo));
    }

    private boolean inAmountRange(@Nullable Money amount) {
        if (amountFrom == null && amountTo == null) {
            return true;
        }
        return amount != null
                && (amountFrom == null || amount.amount().compareTo(amountFrom.amount()) >= 0)
                && (amountTo == null || amount.amount().compareTo(amountTo.amount()) <= 0);
    }

    private boolean hasPurpose(@Nullable String purpose) {
        if (purposeContains == null) {
            return true;
        }
        return purpose != null && lowerCase(purpose).contains(lowerCase(purposeContains));
    }

    private Comparator<Payment> order() {
        return switch (sort) {
            case DATE_DESC -> NEWEST_FIRST;
            case DATE_ASC -> OLDEST_FIRST;
            case AMOUNT_DESC -> Comparator
                    .comparing(SearchCriteria::amountValue, Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(NEWEST_FIRST);
            case AMOUNT_ASC -> Comparator
                    .comparing(SearchCriteria::amountValue, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(NEWEST_FIRST);
        };
    }

    private static @Nullable BigDecimal amountValue(Payment payment) {
        return payment.amount() == null ? null : payment.amount().amount();
    }

    private static String lowerCase(String text) {
        return text.toLowerCase(Locale.ROOT);
    }
}
