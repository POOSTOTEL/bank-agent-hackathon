package by.bankagent.bankadapter.payment;

import java.time.LocalDate;

import by.bankagent.contracts.bankadapter.PaymentStatus;
import org.jspecify.annotations.Nullable;

/**
 * Filters of the payment list; a null filter is not applied.
 *
 * @param dateFrom document date, inclusive
 * @param dateTo   document date, inclusive
 */
record PaymentFilter(
        @Nullable LocalDate dateFrom,
        @Nullable LocalDate dateTo,
        @Nullable PaymentStatus status,
        @Nullable Boolean favorite) {
}
