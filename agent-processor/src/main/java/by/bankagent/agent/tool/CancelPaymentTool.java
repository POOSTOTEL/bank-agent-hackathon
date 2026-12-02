package by.bankagent.agent.tool;

import by.bankagent.agent.client.PaymentClient;
import by.bankagent.agent.text.AgentMessages;
import by.bankagent.contracts.agent.tool.AgentTool;
import by.bankagent.contracts.agent.tool.CancelPaymentParams;
import by.bankagent.contracts.agent.tool.ToolResult;
import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.contracts.payment.PaymentIntentStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Cancels the intent the chat is waiting on. The summary and the effect are built from the intent
 * {@code payment-processor} returned, so the answer and the card both reflect the actual outcome.
 */
@Component
class CancelPaymentTool implements ToolHandler<CancelPaymentParams> {

    private final PaymentIntents intents;
    private final PaymentClient payments;
    private final AgentMessages messages;
    private final NothingPending nothingPending;

    CancelPaymentTool(
            PaymentIntents intents, PaymentClient payments, AgentMessages messages, NothingPending nothingPending) {
        this.intents = intents;
        this.payments = payments;
        this.messages = messages;
        this.nothingPending = nothingPending;
    }

    @Override
    public AgentTool tool() {
        return AgentTool.CANCEL_PAYMENT;
    }

    @Override
    public ToolOutcome execute(CancelPaymentParams parameters, ToolCallContext context) {
        Optional<PaymentIntent> pending = intents.pending(context);
        if (pending.isEmpty()) {
            return nothingPending.outcome(context);
        }
        PaymentIntent cancelled = payments.cancel(pending.get().intentId());
        if (cancelled.status() != PaymentIntentStatus.CANCELLED) {
            // Closed another way in the meantime: the answer must not call it cancelled, the card shows what it is.
            return nothingPending.outcome(Optional.of(cancelled));
        }
        String summary = messages.text("tool.summary.payment.cancelled", PaymentIntents.summaryArguments(cancelled));
        return ToolOutcome.of(ToolResult.success(cancelled, PaymentIntents.sources(cancelled), List.of()), summary)
                .withReferences(List.of(PaymentIntents.reference(cancelled, context.stepId())))
                .withIntentEffect(new IntentEffect(IntentEffectType.CANCELLED, cancelled));
    }
}
