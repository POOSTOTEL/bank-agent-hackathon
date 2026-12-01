package by.bankagent.contracts.bankadapter;

import by.bankagent.contracts.common.Money;

/** Sum of the available balances in one currency. */
public record CurrencyTotal(String currency, Money amount) {
}
