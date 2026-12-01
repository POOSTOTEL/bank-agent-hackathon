package by.bankagent.forecast.cashflow.infra;

import by.bankagent.contracts.bankadapter.BalancesResponse;
import by.bankagent.contracts.bankadapter.BankAdapterApi;
import by.bankagent.contracts.bankadapter.PaymentList;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;

interface BankAdapterClient {

    @GetExchange(BankAdapterApi.BALANCES)
    BalancesResponse balances(@PathVariable("clientId") long clientId);

    /**
     * @param dateFrom ISO date; passed as text because the default conversion of a date is locale-dependent
     */
    @GetExchange(BankAdapterApi.PAYMENTS)
    PaymentList payments(
            @PathVariable("clientId") long clientId, @RequestParam(BankAdapterApi.PARAM_DATE_FROM) String dateFrom);
}
