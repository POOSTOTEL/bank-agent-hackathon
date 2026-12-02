package by.bankagent.agent.tool;

import by.bankagent.agent.text.AgentMessages;
import by.bankagent.contracts.agent.tool.ToolError;
import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.platform.error.ErrorMessages;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * The refusal of a tool that needs an intent awaiting confirmation when the chat has none. When the chat's
 * intent turns out to be closed (expired, or confirmed in the meantime), the refusal carries it, so that its
 * card stops offering a confirmation.
 */
@Component
class NothingPending {

    private final PaymentIntents intents;
    private final AgentMessages messages;
    private final ErrorMessages errorMessages;

    NothingPending(PaymentIntents intents, AgentMessages messages, ErrorMessages errorMessages) {
        this.intents = intents;
        this.messages = messages;
        this.errorMessages = errorMessages;
    }

    /** Nothing was found pending; the chat's latest intent is reported when it has expired. */
    ToolOutcome outcome(ToolCallContext context) {
        return outcome(intents.expiredInsteadOfPending(context));
    }

    /** The intent that was pending is closed now, in the given state. */
    ToolOutcome outcome(Optional<PaymentIntent> closed) {
        ToolFailureCode code = ToolFailureCode.NO_PENDING_PAYMENT;
        ToolOutcome refused = ToolOutcome.failed(new ToolError(
                code.code(), errorMessages.text(code, messages.locale()), code.retryable(), Map.of()));
        return closed
                .map(intent -> refused.withIntentEffect(new IntentEffect(IntentEffectType.NOTHING_PENDING, intent)))
                .orElse(refused);
    }
}
