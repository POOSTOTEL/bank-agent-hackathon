package by.bankagent.agent.client;

import by.bankagent.contracts.bankadapter.BalancesResponse;
import by.bankagent.contracts.bankadapter.BankAdapterApi;
import by.bankagent.contracts.bankadapter.ClientProfile;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

@HttpExchange
public interface BankAdapterClient {

    @GetExchange(BankAdapterApi.CLIENT)
    ClientProfile profile(@PathVariable long clientId);

    @GetExchange(BankAdapterApi.BALANCES)
    BalancesResponse balances(@PathVariable long clientId);
}
