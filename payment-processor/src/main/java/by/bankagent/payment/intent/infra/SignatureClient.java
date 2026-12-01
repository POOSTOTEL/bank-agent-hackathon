package by.bankagent.payment.intent.infra;

import by.bankagent.contracts.bankadapter.BankAdapterApi;
import by.bankagent.contracts.bankadapter.Payment;
import by.bankagent.contracts.bankadapter.SignPaymentRequest;
import by.bankagent.contracts.common.HeaderNames;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

/**
 * The only way this service signs a bank document. It is called from {@code PaymentConfirmation} alone,
 * which an architecture test enforces: a payment leaves for the bank only after the user's OTP.
 */
@HttpExchange
public interface SignatureClient {

    @PostExchange(BankAdapterApi.PAYMENT_SIGNATURE)
    Payment sign(
            @PathVariable long clientId,
            @PathVariable long documentId,
            @RequestHeader(HeaderNames.IDEMPOTENCY_KEY) String idempotencyKey,
            @RequestBody SignPaymentRequest request);
}
