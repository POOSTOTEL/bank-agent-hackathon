package by.bankagent.payment.intent.api;

import java.util.UUID;

import by.bankagent.contracts.common.HeaderNames;
import by.bankagent.contracts.payment.ConfirmPaymentRequest;
import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.contracts.payment.PaymentIntentList;
import by.bankagent.contracts.payment.PaymentIntentStatus;
import by.bankagent.contracts.payment.PaymentProcessorApi;
import by.bankagent.contracts.payment.PreparePaymentRequest;
import by.bankagent.payment.intent.Intent;
import by.bankagent.payment.intent.PaymentConfirmation;
import by.bankagent.payment.intent.PaymentIntents;
import by.bankagent.payment.intent.PaymentPreparation;
import jakarta.validation.Valid;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class PaymentIntentController {

    private final PaymentPreparation preparation;
    private final PaymentConfirmation confirmation;
    private final PaymentIntents intents;

    PaymentIntentController(PaymentPreparation preparation, PaymentConfirmation confirmation, PaymentIntents intents) {
        this.preparation = preparation;
        this.confirmation = confirmation;
        this.intents = intents;
    }

    @PostMapping(PaymentProcessorApi.CLIENT_PAYMENT_INTENTS)
    @ResponseStatus(HttpStatus.CREATED)
    PaymentIntent prepare(@PathVariable long clientId, @Valid @RequestBody PreparePaymentRequest request) {
        return preparation.prepare(clientId, request).toContract();
    }

    @GetMapping(PaymentProcessorApi.CLIENT_PAYMENT_INTENTS)
    PaymentIntentList list(
            @PathVariable long clientId,
            @RequestParam(name = PaymentProcessorApi.PARAM_CHAT_ID, required = false) @Nullable String chatId,
            @RequestParam(name = PaymentProcessorApi.PARAM_STATUS, required = false)
            @Nullable PaymentIntentStatus status) {
        return new PaymentIntentList(
                intents.list(clientId, chatId, status).stream().map(Intent::toContract).toList());
    }

    @GetMapping(PaymentProcessorApi.PAYMENT_INTENT)
    PaymentIntent get(@PathVariable UUID intentId, @RequestHeader(HeaderNames.CLIENT_ID) long clientId) {
        return intents.current(intentId, clientId).toContract();
    }

    @PostMapping(PaymentProcessorApi.PAYMENT_INTENT_CONFIRM)
    PaymentIntent confirm(
            @PathVariable UUID intentId,
            @RequestHeader(HeaderNames.CLIENT_ID) long clientId,
            @Valid @RequestBody ConfirmPaymentRequest request) {
        return confirmation.confirm(intentId, clientId, request.otp(), request.requisitesHash()).toContract();
    }

    @PostMapping(PaymentProcessorApi.PAYMENT_INTENT_CANCEL)
    PaymentIntent cancel(@PathVariable UUID intentId, @RequestHeader(HeaderNames.CLIENT_ID) long clientId) {
        return intents.cancel(intentId, clientId).toContract();
    }
}
