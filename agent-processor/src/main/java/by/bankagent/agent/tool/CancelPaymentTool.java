package by.bankagent.agent.tool;

import by.bankagent.agent.client.PaymentClient;
import by.bankagent.agent.text.AgentMessages;
import by.bankagent.contracts.agent.tool.AgentTool;
import by.bankagent.contracts.agent.tool.CancelPaymentParams;
import by.bankagent.contracts.agent.tool.ToolResult;
import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.platform.error.ApiException;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
class CancelPaymentTool implements ToolHandler<CancelPaymentParams> {

    private final PaymentIntents intents;
    private final PaymentClient payments;
    private final AgentMessages messages;

    CancelPaymentTool(PaymentIntents intents, PaymentClient payments, AgentMessages messages) {
        this.intents = intents;
        this.payments = payments;
        this.messages = messages;
    }

    @Override
    public AgentTool tool() {
        return AgentTool.CANCEL_PAYMENT;
    }

    @Override
    public ToolOutcome execute(CancelPaymentParams parameters, ToolCallContext context) {
        PaymentIntent pending = intents.pending(context)
                .orElseThrow(() -> new ApiException(ToolFailureCode.NO_PENDING_PAYMENT));
        PaymentIntent cancelled = payments.cancel(pending.intentId());
        String summary = messages.text("tool.summary.payment.cancelled", PaymentIntents.summaryArguments(cancelled));
        return ToolOutcome.of(ToolResult.success(cancelled, PaymentIntents.sources(cancelled), List.of()), summary)
                .withReferences(List.of(PaymentIntents.reference(cancelled, context.stepId())))
                .withIntentEffect(new IntentEffect(IntentEffectType.CANCELLED, cancelled));
    }
}
