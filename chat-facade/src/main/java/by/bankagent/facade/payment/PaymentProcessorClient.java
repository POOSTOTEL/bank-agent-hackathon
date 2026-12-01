package by.bankagent.facade.payment;

import by.bankagent.contracts.payment.ConfirmPaymentRequest;
import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.contracts.payment.PaymentProcessorApi;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

/** The part of the internal API of {@code payment-processor} the facade calls for the UI. */
@HttpExchange
public interface PaymentProcessorClient {

    @GetExchange(PaymentProcessorApi.PAYMENT_INTENT)
    PaymentIntent intent(@PathVariable String intentId);

    /** The only call of the facade that leads to a signature; made from the OTP confirmation endpoint alone. */
    @PostExchange(PaymentProcessorApi.PAYMENT_INTENT_CONFIRM)
    PaymentIntent confirm(@PathVariable String intentId, @RequestBody ConfirmPaymentRequest request);

    @PostExchange(PaymentProcessorApi.PAYMENT_INTENT_CANCEL)
    PaymentIntent cancel(@PathVariable String intentId);
}
