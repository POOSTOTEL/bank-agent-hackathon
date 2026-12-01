package by.bankagent.forecast.cashflow;

import java.math.BigDecimal;

/**
 * @param currency ISO 4217 alphabetic code
 */
public record AccountFunds(String account, String currency, BigDecimal balance) {

    public AccountFunds {
        balance = Kopecks.round(balance);
    }
}
