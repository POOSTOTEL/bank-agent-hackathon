package by.bankagent.bankadapter.balance;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import by.bankagent.bankadapter.bank.BankBalance;
import by.bankagent.bankadapter.bank.BankGateway;
import by.bankagent.bankadapter.client.ClientProfileService;
import by.bankagent.contracts.bankadapter.AccountBalance;
import by.bankagent.contracts.bankadapter.BalancesResponse;
import by.bankagent.contracts.bankadapter.CurrencyTotal;
import by.bankagent.contracts.bankadapter.UnavailableAccount;
import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.contracts.common.Money;
import by.bankagent.platform.error.ApiException;
import by.bankagent.platform.error.ErrorMessages;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
class BalanceService {

    private static final Logger log = LoggerFactory.getLogger(BalanceService.class);

    private final ClientProfileService profiles;
    private final BankGateway bank;
    private final ErrorMessages errorMessages;

    BalanceService(ClientProfileService profiles, BankGateway bank, ErrorMessages errorMessages) {
        this.profiles = profiles;
        this.bank = bank;
        this.errorMessages = errorMessages;
    }

    /**
     * Balances of every account of the client. An account the bank failed to answer for is listed as
     * unavailable with the reason instead of failing the whole answer.
     *
     * @param locale language of the reasons
     */
    BalancesResponse balances(long clientId, Locale locale) {
        List<AccountBalance> balances = new ArrayList<>();
        List<UnavailableAccount> unavailable = new ArrayList<>();
        for (String account : profiles.profile(clientId).accounts()) {
            try {
                balances.add(toAccountBalance(bank.balance(clientId, account)));
            } catch (ApiException failure) {
                unavailable.add(unavailable(account, failure, locale));
            }
        }
        return new BalancesResponse(clientId, balances, unavailable, totals(balances));
    }

    private UnavailableAccount unavailable(String account, ApiException failure, Locale locale) {
        if (!(failure.errorCode() instanceof CommonErrorCode reason)) {
            throw failure;
        }
        log.warn("Balance of account {} is unavailable: {}", account, reason);
        return new UnavailableAccount(account, reason, errorMessages.text(reason, locale));
    }

    private static AccountBalance toAccountBalance(BankBalance balance) {
        return new AccountBalance(
                balance.accountNumber(), balance.currency().alphaCode(), Money.parse(balance.balance()));
    }

    private static List<CurrencyTotal> totals(List<AccountBalance> balances) {
        Map<String, BigDecimal> sums = new LinkedHashMap<>();
        for (AccountBalance balance : balances) {
            sums.merge(balance.currency(), balance.balance().amount(), BigDecimal::add);
        }
        return sums.entrySet().stream()
                .map(sum -> new CurrencyTotal(sum.getKey(), new Money(sum.getValue())))
                .toList();
    }
}
