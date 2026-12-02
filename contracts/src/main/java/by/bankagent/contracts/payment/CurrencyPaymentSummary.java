package by.bankagent.contracts.payment;

import by.bankagent.contracts.common.Money;

/**
 * Totals of the payments in one currency. Amounts of different currencies are never added together.
 *
 * @param currency ISO 4217 alphabetic code, for example {@code BYN}
 * @param count    number of payments
 * @param total    exact sum of their amounts
 * @param average  {@code total / count}, rounded half up to two fraction digits
 */
public record CurrencyPaymentSummary(String currency, int count, Money total, Money average) {
}
