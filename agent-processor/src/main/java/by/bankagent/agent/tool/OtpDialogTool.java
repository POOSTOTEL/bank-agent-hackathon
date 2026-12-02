package by.bankagent.agent.tool;

import by.bankagent.agent.text.AgentMessages;
import by.bankagent.contracts.agent.tool.AgentTool;
import by.bankagent.contracts.agent.tool.OtpDialogRequest;
import by.bankagent.contracts.agent.tool.RequestOtpDialogParams;
import by.bankagent.contracts.agent.tool.ToolResult;
import by.bankagent.contracts.payment.PaymentIntent;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Asks the UI to open the OTP dialog for the pending intent. It signs nothing: the signature is sent
 * only by the UI, from that dialog, to the confirmation method.
 */
@Component
class OtpDialogTool implements ToolHandler<RequestOtpDialogParams> {

    private final PaymentIntents intents;
    private final AgentMessages messages;
    private final NothingPending nothingPending;

    OtpDialogTool(PaymentIntents intents, AgentMessages messages, NothingPending nothingPending) {
        this.intents = intents;
        this.messages = messages;
        this.nothingPending = nothingPending;
    }

    @Override
    public AgentTool tool() {
        return AgentTool.REQUEST_OTP_DIALOG;
    }

    @Override
    public ToolOutcome execute(RequestOtpDialogParams parameters, ToolCallContext context) {
        Optional<PaymentIntent> found = intents.pending(context);
        if (found.isEmpty()) {
            return nothingPending.outcome(context);
        }
        PaymentIntent pending = found.get();
        String summary = messages.text("tool.summary.otp.requested", PaymentIntents.summaryArguments(pending));
        return ToolOutcome.of(
                        ToolResult.success(new OtpDialogRequest(pending.intentId()), PaymentIntents.sources(pending), List.of()),
                        summary)
                .withIntentEffect(new IntentEffect(IntentEffectType.OTP_DIALOG_REQUESTED, pending));
    }
}
