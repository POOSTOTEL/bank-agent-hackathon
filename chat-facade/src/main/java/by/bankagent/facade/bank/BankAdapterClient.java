package by.bankagent.facade.bank;

import java.time.LocalDate;

import by.bankagent.contracts.bankadapter.BalancesResponse;
import by.bankagent.contracts.bankadapter.BankAdapterApi;
import by.bankagent.contracts.bankadapter.ClientProfile;
import by.bankagent.contracts.bankadapter.PaymentList;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

/** The part of the internal API of {@code bank-adapter} the facade reads. */
@HttpExchange
public interface BankAdapterClient {

    @GetExchange(BankAdapterApi.CLIENT)
    ClientProfile profile(@PathVariable long clientId);

    @GetExchange(BankAdapterApi.BALANCES)
    BalancesResponse balances(@PathVariable long clientId);

    /** Documents dated from {@code dateFrom}, inclusive, in every status. */
    @GetExchange(BankAdapterApi.PAYMENTS)
    PaymentList paymentsSince(
            @PathVariable long clientId,
            @RequestParam(BankAdapterApi.PARAM_DATE_FROM) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom);
}
