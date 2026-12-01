package by.bankagent.mock.account;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import by.bankagent.mock.account.AccountLedger.Withdrawal;
import by.bankagent.mock.support.Seeds;
import org.junit.jupiter.api.Test;

class AccountLedgerTest {

    private static final long CLIENT = 2000000023L;
    private static final String ACCOUNT = "BY65BPSB30121926726139330221";

    private final AccountLedger ledger = new AccountLedger(Seeds.organizers());

    @Test
    void startsWithBalancesFromSeedData() {
        assertThat(ledger.findByNumber(ACCOUNT))
                .containsExactly(new AccountBalance(CLIENT, ACCOUNT, new BigDecimal("11040")));
        assertThat(ledger.hasAccount(CLIENT, ACCOUNT)).isTrue();
    }

    @Test
    void doesNotKnowAccountOfAnotherClient() {
        assertThat(ledger.hasAccount(2000000020L, ACCOUNT)).isFalse();
        assertThat(ledger.findByNumber("BY00UNKNOWN")).isEmpty();
    }

    @Test
    void withdrawsAmountUpToWholeBalance() {
        assertThat(ledger.withdraw(CLIENT, ACCOUNT, new BigDecimal("11040.00"))).isEqualTo(Withdrawal.DONE);

        assertThat(ledger.findByNumber(ACCOUNT).getFirst().amount()).isEqualByComparingTo("0");
    }

    @Test
    void refusesToWithdrawMoreThanBalanceAndKeepsIt() {
        assertThat(ledger.withdraw(CLIENT, ACCOUNT, new BigDecimal("11040.01")))
                .isEqualTo(Withdrawal.INSUFFICIENT_FUNDS);

        assertThat(ledger.findByNumber(ACCOUNT).getFirst().amount()).isEqualByComparingTo("11040");
    }

    @Test
    void reportsMissingBalanceForAccountTheClientDoesNotHave() {
        assertThat(ledger.withdraw(2000000020L, ACCOUNT, BigDecimal.ONE)).isEqualTo(Withdrawal.NO_BALANCE);
    }

    @Test
    void resetReturnsBalancesToSeedData() {
        ledger.withdraw(CLIENT, ACCOUNT, new BigDecimal("40.00"));

        ledger.reset();

        assertThat(ledger.findByNumber(ACCOUNT).getFirst().amount()).isEqualByComparingTo("11040");
    }
}
