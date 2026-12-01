package by.bankagent.payment.intent;

import by.bankagent.contracts.common.Money;

/**
 * @param currency ISO 4217 alphabetic code of the account
 */
public record AccountFunds(String account, String currency, Money available) {
}
