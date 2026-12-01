package by.bankagent.facade.payment.api;

import java.util.List;

import by.bankagent.contracts.payment.ConfirmPaymentRequest;
import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.facade.chat.api.ChatMessageResponse;
import by.bankagent.facade.payment.PaymentIntentService;
import by.bankagent.facade.payment.PaymentIntentService.IntentState;
import by.bankagent.facade.session.SessionPrincipal;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payment-intents/{intentId}")
class PaymentIntentController {

    private final PaymentIntentService intents;

    PaymentIntentController(PaymentIntentService intents) {
        this.intents = intents;
    }

    @GetMapping
    PaymentIntentStateResponse get(SessionPrincipal principal, @PathVariable String intentId) {
        return PaymentIntentStateResponse.of(intents.get(principal, intentId));
    }

    @PostMapping("/confirm")
    PaymentIntentStateResponse confirm(
            SessionPrincipal principal, @PathVariable String intentId, @Valid @RequestBody ConfirmPaymentRequest request) {
        return PaymentIntentStateResponse.of(intents.confirm(principal, intentId, request));
    }

    @PostMapping("/cancel")
    PaymentIntentStateResponse cancel(SessionPrincipal principal, @PathVariable String intentId) {
        return PaymentIntentStateResponse.of(intents.cancel(principal, intentId));
    }

    record PaymentIntentStateResponse(PaymentIntent intent, List<ChatMessageResponse> eventMessages) {

        static PaymentIntentStateResponse of(IntentState state) {
            return new PaymentIntentStateResponse(state.intent(), ChatMessageResponse.of(state.eventMessages()));
        }
    }
}
