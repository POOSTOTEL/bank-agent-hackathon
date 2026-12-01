package by.bankagent.agent.tool;

import by.bankagent.agent.client.PaymentClient;
import by.bankagent.agent.trace.FoundReference;
import by.bankagent.agent.trace.ReferenceKind;
import by.bankagent.contracts.common.SourceRef;
import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.contracts.payment.PaymentIntentStatus;
import by.bankagent.contracts.payment.RequisiteSource;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** What the payment tools share: the pending intent of the chat and the trace form of an intent. */
@Component
public class PaymentIntents {

    private final PaymentClient payments;

    PaymentIntents(PaymentClient payments) {
        this.payments = payments;
    }

    /** The intent of the chat that awaits confirmation, as {@code payment-processor} sees it now. */
    Optional<PaymentIntent> pending(ToolCallContext context) {
        return payments.intents(context.clientId(), context.chatId(), PaymentIntentStatus.AWAITING_CONFIRMATION)
                .items()
                .stream()
                .findFirst();
    }

    /** Where the requisites of the intent were taken from, without repeats. */
    public static List<SourceRef> sources(PaymentIntent intent) {
        return intent.requisiteSources().stream().map(RequisiteSource::source).distinct().toList();
    }

    public static FoundReference reference(PaymentIntent intent, String stepId) {
        Map<String, Object> attributes = new LinkedHashMap<>();
        attributes.put(FoundReference.INTENT_ID, intent.intentId());
        attributes.put(FoundReference.INTENT_STATUS, intent.status().name());
        attributes.put(FoundReference.INTENT_EXPIRES_AT, intent.expiresAt().toString());
        attributes.put("documentId", intent.documentId());
        attributes.put("amount", intent.requisites().amount().toString());
        attributes.put("currency", intent.requisites().currency());
        attributes.put("recipientName", intent.requisites().recipient().name());
        return new FoundReference(ReferenceKind.PAYMENT_INTENT, stepId, attributes);
    }

    /** Amount, currency and recipient: the arguments of every summary text about an intent. */
    public static Object[] summaryArguments(PaymentIntent intent) {
        return new Object[] {
            intent.requisites().amount().toString(), intent.requisites().currency(), intent.requisites().recipient().name()
        };
    }
}
