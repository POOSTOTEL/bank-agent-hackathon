package by.bankagent.bankadapter.bank;

/**
 * @param balance decimal string, for example {@code 15420.50}
 */
public record BankBalance(String accountNumber, Currency currency, String balance) {

    /**
     * @param alphaCode ISO 4217 alphabetic code
     */
    public record Currency(String alphaCode) {
    }
}
