package by.bankagent.mock.account;

import java.math.RoundingMode;

record BalanceView(String accountNumber, long clientId, Currency currency, String balance) {

    private static final Currency BYN = new Currency("933", "BYN");

    static BalanceView of(AccountBalance account) {
        String amount = account.amount().setScale(2, RoundingMode.UNNECESSARY).toPlainString();
        return new BalanceView(account.accountNumber(), account.clientId(), BYN, amount);
    }

    record Currency(String code, String alphaCode) {
    }
}
