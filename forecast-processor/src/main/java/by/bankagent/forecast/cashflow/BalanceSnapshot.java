package by.bankagent.forecast.cashflow;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Projected total balance at the end of {@code date}. */
public record BalanceSnapshot(LocalDate date, BigDecimal balance) {
}
