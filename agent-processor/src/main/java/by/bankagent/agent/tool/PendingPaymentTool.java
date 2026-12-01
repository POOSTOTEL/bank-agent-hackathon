package by.bankagent.agent.tool;

import by.bankagent.agent.text.AgentMessages;
import by.bankagent.contracts.agent.tool.AgentTool;
import by.bankagent.contracts.agent.tool.GetPendingPaymentParams;
import by.bankagent.contracts.agent.tool.ToolResult;
import by.bankagent.contracts.payment.PaymentIntent;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
class PendingPaymentTool implements ToolHandler<GetPendingPaymentParams> {

    private final PaymentIntents intents;
    private final AgentMessages messages;

    PendingPaymentTool(PaymentIntents intents, AgentMessages messages) {
        this.intents = intents;
        this.messages = messages;
    }

    @Override
    public AgentTool tool() {
        return AgentTool.GET_PENDING_PAYMENT;
    }

    @Override
    public ToolOutcome execute(GetPendingPaymentParams parameters, ToolCallContext context) {
        Optional<PaymentIntent> pending = intents.pending(context);
        if (pending.isEmpty()) {
            return ToolOutcome.of(
                            ToolResult.success(null, List.of(), List.of()),
                            messages.text("tool.summary.payment.nothing-pending"))
                    .withIntentEffect(new IntentEffect(IntentEffectType.NOTHING_PENDING, null));
        }
        PaymentIntent intent = pending.get();
        String summary = messages.text("tool.summary.payment.pending", PaymentIntents.summaryArguments(intent));
        return ToolOutcome.of(ToolResult.success(intent, PaymentIntents.sources(intent), List.of()), summary)
                .withReferences(List.of(PaymentIntents.reference(intent, context.stepId())))
                .withIntentEffect(new IntentEffect(IntentEffectType.PENDING_FOUND, intent));
    }
}
