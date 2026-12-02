package by.bankagent.agent.client;

import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.contracts.payment.PaymentIntentList;
import by.bankagent.contracts.payment.PaymentIntentStatus;
import by.bankagent.contracts.payment.PaymentProcessorApi;
import by.bankagent.contracts.payment.PaymentSearchRequest;
import by.bankagent.contracts.payment.PaymentSearchResponse;
import by.bankagent.contracts.payment.PaymentSummaryRequest;
import by.bankagent.contracts.payment.PaymentSummaryResponse;
import by.bankagent.contracts.payment.PreparePaymentRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

/** The agent's part of the {@code payment-processor} API. Confirmation is deliberately absent: only the UI signs. */
@HttpExchange
public interface PaymentClient {

    @PostExchange(PaymentProcessorApi.PAYMENT_SEARCH)
    PaymentSearchResponse search(@PathVariable long clientId, @RequestBody PaymentSearchRequest request);

    @PostExchange(PaymentProcessorApi.PAYMENT_SUMMARY)
    PaymentSummaryResponse summarize(@PathVariable long clientId, @RequestBody PaymentSummaryRequest request);

    @PostExchange(PaymentProcessorApi.CLIENT_PAYMENT_INTENTS)
    PaymentIntent prepare(@PathVariable long clientId, @RequestBody PreparePaymentRequest request);

    /**
     * Intents of the chat, newest first; an overdue intent is listed as expired.
     *
     * @param status only intents in this status; null for every intent of the chat
     */
    @GetExchange(PaymentProcessorApi.CLIENT_PAYMENT_INTENTS)
    PaymentIntentList intents(
            @PathVariable long clientId,
            @RequestParam(PaymentProcessorApi.PARAM_CHAT_ID) String chatId,
            @RequestParam(name = PaymentProcessorApi.PARAM_STATUS, required = false) @Nullable PaymentIntentStatus status);

    @PostExchange(PaymentProcessorApi.PAYMENT_INTENT_CANCEL)
    PaymentIntent cancel(@PathVariable String intentId);
}
