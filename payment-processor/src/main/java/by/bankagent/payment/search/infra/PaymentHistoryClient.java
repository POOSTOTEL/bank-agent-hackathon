package by.bankagent.payment.search.infra;

import by.bankagent.contracts.bankadapter.BankAdapterApi;
import by.bankagent.contracts.bankadapter.PaymentList;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

@HttpExchange
public interface PaymentHistoryClient {

    /** Every payment document of the client: {@code bank-adapter} reads all pages of the bank. */
    @GetExchange(BankAdapterApi.PAYMENTS)
    PaymentList payments(@PathVariable long clientId);
}
