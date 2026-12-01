package by.bankagent.forecast.cashflow;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.jspecify.annotations.Nullable;

/**
 * A payment the user intends to make.
 *
 * @param date    null when the user named no day
 * @param account account the forecast is limited to; null for a forecast over all accounts
 */
public record PlannedDebit(
        @Nullable LocalDate date, BigDecimal amount, @Nullable String description, @Nullable String account) {
}
