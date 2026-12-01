package by.bankagent.payment.intent.infra;

import by.bankagent.contracts.bankadapter.BalancesResponse;
import by.bankagent.contracts.bankadapter.BankAdapterApi;
import by.bankagent.contracts.bankadapter.ClientProfile;
import by.bankagent.contracts.bankadapter.CounterpartyList;
import by.bankagent.contracts.bankadapter.CreatePaymentDraftRequest;
import by.bankagent.contracts.bankadapter.Payment;
import by.bankagent.contracts.common.HeaderNames;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

/** Calls of {@code bank-adapter} needed to prepare a payment. Signing is deliberately not here: see {@link SignatureClient}. */
@HttpExchange
interface BankAdapterClient {

    @GetExchange(BankAdapterApi.CLIENT)
    ClientProfile client(@PathVariable long clientId);

    @GetExchange(BankAdapterApi.BALANCES)
    BalancesResponse balances(@PathVariable long clientId);

    @GetExchange(BankAdapterApi.COUNTERPARTIES)
    CounterpartyList counterparties(@PathVariable long clientId);

    @GetExchange(BankAdapterApi.PAYMENT)
    Payment payment(@PathVariable long clientId, @PathVariable long documentId);

    @PostExchange(BankAdapterApi.PAYMENT_DRAFTS)
    Payment createDraft(
            @PathVariable long clientId,
            @RequestHeader(HeaderNames.IDEMPOTENCY_KEY) String idempotencyKey,
            @RequestBody CreatePaymentDraftRequest request);
}
