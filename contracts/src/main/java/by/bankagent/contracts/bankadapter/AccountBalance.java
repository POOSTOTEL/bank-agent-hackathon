package by.bankagent.contracts.bankadapter;

import by.bankagent.contracts.common.Money;

/**
 * @param currency ISO 4217 alphabetic code, for example {@code BYN}
 */
public record AccountBalance(String account, String currency, Money balance) {
}
