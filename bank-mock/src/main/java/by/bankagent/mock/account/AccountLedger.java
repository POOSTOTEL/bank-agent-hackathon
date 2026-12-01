package by.bankagent.mock.account;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import by.bankagent.mock.common.Resettable;
import by.bankagent.mock.seed.SeedData;
import org.springframework.stereotype.Component;

/**
 * Account balances. The hackathon data lists some account numbers for two clients at once,
 * so a balance is identified by the client together with the account number.
 * The set of accounts never changes after start-up: only their balances do.
 */
@Component
public class AccountLedger implements Resettable {

    public enum Withdrawal { DONE, INSUFFICIENT_FUNDS, NO_BALANCE }

    private final SeedData seed;
    private final Map<AccountKey, BigDecimal> balances = new LinkedHashMap<>();

    public AccountLedger(SeedData seed) {
        this.seed = seed;
        reset();
    }

    @Override
    public synchronized void reset() {
        seed.balances().forEach(row ->
                balances.put(new AccountKey(row.clientId(), row.accountNumber()), row.balance()));
    }

    public synchronized List<AccountBalance> findByNumber(String accountNumber) {
        return balances.entrySet().stream()
                .filter(entry -> entry.getKey().accountNumber().equals(accountNumber))
                .map(entry -> new AccountBalance(entry.getKey().clientId(), accountNumber, entry.getValue()))
                .toList();
    }

    public synchronized boolean hasAccount(long clientId, String accountNumber) {
        return balances.containsKey(new AccountKey(clientId, accountNumber));
    }

    public synchronized Withdrawal withdraw(long clientId, String accountNumber, BigDecimal amount) {
        AccountKey account = new AccountKey(clientId, accountNumber);
        BigDecimal balance = balances.get(account);
        if (balance == null) {
            return Withdrawal.NO_BALANCE;
        }
        if (balance.compareTo(amount) < 0) {
            return Withdrawal.INSUFFICIENT_FUNDS;
        }
        balances.put(account, balance.subtract(amount));
        return Withdrawal.DONE;
    }

    private record AccountKey(long clientId, String accountNumber) {
    }
}
