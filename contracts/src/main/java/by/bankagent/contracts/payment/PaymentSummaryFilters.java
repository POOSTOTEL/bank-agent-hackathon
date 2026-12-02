package by.bankagent.contracts.payment;

import java.time.LocalDate;
import java.util.List;

import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.common.Money;
import org.jspecify.annotations.Nullable;

/**
 * The filters the totals were computed with, defaults included.
 *
 * @param counterpartyUnp  UNP the {@code counterparty} query was resolved to; null when no counterparty filter applied
 * @param counterpartyName name of the resolved counterparty
 * @param dateFrom         inclusive; null when the period is open on this side
 * @param dateTo           inclusive; null when the period is open on this side
 */
public record PaymentSummaryFilters(
        @Nullable String counterpartyUnp,
        @Nullable String counterpartyName,
        @Nullable LocalDate dateFrom,
        @Nullable LocalDate dateTo,
        @Nullable Money amountFrom,
        @Nullable Money amountTo,
        @Nullable String purposeContains,
        List<PaymentStatus> statuses) {

    public PaymentSummaryFilters {
        statuses = List.copyOf(statuses);
    }
}
