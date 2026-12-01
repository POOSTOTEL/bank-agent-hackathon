package by.bankagent.retrieval.counterparty.infra;

import by.bankagent.contracts.bankadapter.BankAdapterApi;
import by.bankagent.contracts.bankadapter.CounterpartyList;
import by.bankagent.contracts.bankadapter.PaymentList;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

@HttpExchange
interface BankAdapterClient {

    @GetExchange(BankAdapterApi.COUNTERPARTIES)
    CounterpartyList counterparties(@PathVariable("clientId") long clientId);

    /**
     * @param dateFrom ISO date, inclusive
     */
    @GetExchange(BankAdapterApi.PAYMENTS)
    PaymentList payments(
            @PathVariable("clientId") long clientId, @RequestParam(BankAdapterApi.PARAM_DATE_FROM) String dateFrom);
}
