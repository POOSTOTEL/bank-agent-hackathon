package by.bankagent.contracts.forecast;

import java.time.LocalDate;

import by.bankagent.contracts.common.Money;

/** Projected total balance at the end of {@code date}. */
public record BalancePoint(LocalDate date, Money balance) {
}
