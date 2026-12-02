package by.bankagent.agent.tool;

import by.bankagent.agent.client.PaymentClient;
import by.bankagent.agent.trace.FoundReference;
import by.bankagent.agent.trace.ReferenceKind;
import by.bankagent.contracts.common.SourceRef;
import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.contracts.payment.PaymentIntentCloseReason;
import by.bankagent.contracts.payment.PaymentIntentStatus;
import by.bankagent.contracts.payment.RequisiteSource;
import by.bankagent.platform.error.ApiException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** What the payment tools share: the pending intent of the chat and the trace form of an intent. */
@Component
public class PaymentIntents {

    private static final Logger log = LoggerFactory.getLogger(PaymentIntents.class);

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

    /**
     * The chat's latest intent when it has expired: found where a pending one was looked for, its card has to show
     * that it expired. Empty when the latest intent is in another status or cannot be read now: the lookup only
     * completes the answer and never fails the tool call.
     */
    Optional<PaymentIntent> expiredInsteadOfPending(ToolCallContext context) {
        return latestIn(context, null).filter(intent -> intent.status() == PaymentIntentStatus.EXPIRED);
    }

    /**
     * The intent of the chat that awaited confirmation before a new one was prepared, in its state now.
     * Empty when it cannot be read: the new intent is prepared all the same.
     */
    Optional<PaymentIntent> pendingBeforePreparation(ToolCallContext context) {
        try {
            return pending(context);
        } catch (ApiException unreadable) {
            log.warn("Pending intent of chat {} could not be read before a new one: {}", context.chatId(),
                    unreadable.errorCode().code());
            return Optional.empty();
        }
    }

    /** The given intent of the chat if it is now cancelled as superseded by a newer one. */
    Optional<PaymentIntent> supersededState(ToolCallContext context, String intentId) {
        try {
            return payments.intents(context.clientId(), context.chatId(), PaymentIntentStatus.CANCELLED).items()
                    .stream()
                    .filter(intent -> intent.intentId().equals(intentId))
                    .filter(intent -> intent.closeReason() == PaymentIntentCloseReason.SUPERSEDED)
                    .findFirst();
        } catch (ApiException unreadable) {
            log.warn("Replaced intent {} could not be read: {}", intentId, unreadable.errorCode().code());
            return Optional.empty();
        }
    }

    private Optional<PaymentIntent> latestIn(ToolCallContext context, @Nullable PaymentIntentStatus status) {
        try {
            return payments.intents(context.clientId(), context.chatId(), status).items().stream().findFirst();
        } catch (ApiException unreadable) {
            log.warn("Intents of chat {} could not be read: {}", context.chatId(), unreadable.errorCode().code());
            return Optional.empty();
        }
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
