package by.bankagent.bankadapter.balance;

import java.util.Locale;

import by.bankagent.contracts.bankadapter.BankAdapterApi;
import by.bankagent.contracts.bankadapter.BalancesResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
class BalanceController {

    private final BalanceService balances;

    BalanceController(BalanceService balances) {
        this.balances = balances;
    }

    @GetMapping(BankAdapterApi.BALANCES)
    BalancesResponse balances(@PathVariable long clientId, Locale locale) {
        return balances.balances(clientId, locale);
    }
}
