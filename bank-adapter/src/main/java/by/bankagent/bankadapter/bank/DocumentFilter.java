package by.bankagent.bankadapter.bank;

import java.time.LocalDate;

import org.jspecify.annotations.Nullable;

/**
 * Filters of the bank's document list; a null filter is not applied.
 *
 * @param statusId numeric status code of the bank
 * @param dateFrom document date, inclusive
 * @param dateTo   document date, inclusive
 */
public record DocumentFilter(
        @Nullable Integer statusId,
        @Nullable LocalDate dateFrom,
        @Nullable LocalDate dateTo,
        @Nullable Boolean favorite) {

    public static final DocumentFilter NONE = new DocumentFilter(null, null, null, null);
}
