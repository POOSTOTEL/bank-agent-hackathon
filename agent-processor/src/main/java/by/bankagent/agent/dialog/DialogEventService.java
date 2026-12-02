package by.bankagent.agent.dialog;

import by.bankagent.agent.text.AgentMessages;
import by.bankagent.agent.tool.PaymentIntents;
import by.bankagent.agent.trace.FoundReference;
import by.bankagent.agent.trace.RecordedStep;
import by.bankagent.agent.trace.TraceRepository;
import by.bankagent.agent.trace.TurnKind;
import by.bankagent.agent.trace.TurnStart;
import by.bankagent.contracts.agent.AgentReply;
import by.bankagent.contracts.agent.AnswerFact;
import by.bankagent.contracts.agent.DialogEventRequest;
import by.bankagent.contracts.agent.DialogEventType;
import by.bankagent.contracts.agent.StepStatus;
import by.bankagent.contracts.agent.StepType;
import by.bankagent.contracts.agent.TurnStatus;
import by.bankagent.contracts.agent.TurnStep;
import by.bankagent.contracts.agent.UiAction;
import by.bankagent.contracts.agent.UiActionType;
import by.bankagent.contracts.common.SourceRef;
import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.contracts.payment.PaymentIntentCloseReason;
import by.bankagent.contracts.payment.PaymentIntentStatus;
import by.bankagent.platform.context.CallContext;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

/**
 * Brings a change of a payment intent made outside a turn (confirmation, cancellation, expiry,
 * replacement) into the dialog: the change becomes a step of the trace the agent can later refer to,
 * the dialog state stops treating the intent as pending, and the caller gets the message for the chat.
 */
@Service
public class DialogEventService {

    private static final int EVENT_STEP_NUMBER = 1;
    private static final String ARGUMENT_EVENT = "event";
    private static final String ARGUMENT_INTENT_ID = "intentId";

    private final TraceRepository trace;
    private final DialogStateService states;
    private final AgentMessages messages;
    private final Clock clock;

    DialogEventService(TraceRepository trace, DialogStateService states, AgentMessages messages, Clock clock) {
        this.trace = trace;
        this.states = states;
        this.messages = messages;
        this.clock = clock;
    }

    public AgentReply record(DialogEventRequest event) {
        String turnId = UUID.randomUUID().toString();
        CallContext.bindChat(event.chatId());
        CallContext.bindTurn(turnId);
        Instant occurredAt = clock.instant();
        PaymentIntent intent = event.paymentIntent();
        String stepId = turnId + ":" + EVENT_STEP_NUMBER;
        String text = text(event.type(), intent);
        List<SourceRef> sources = List.of(SourceRef.paymentDocument(intent.documentId(), intent.bankReference()));
        FoundReference reference = PaymentIntents.reference(intent, stepId);
        TurnStep step = new TurnStep(
                stepId, EVENT_STEP_NUMBER, StepType.DIALOG_EVENT, null, arguments(event), text, sources,
                StepStatus.SUCCEEDED, null, 0);
        // Every event closes the intent: its cards and OTP dialog in the chat take the final state.
        List<UiAction> actions = intent.status() == PaymentIntentStatus.AWAITING_CONFIRMATION
                ? List.of()
                : List.of(new UiAction(UiActionType.UPDATE_PAYMENT_STATUS, intent));
        AgentReply reply = new AgentReply(
                turnId, TurnStatus.COMPLETED, text, List.of(new AnswerFact(text, stepId, sources)), List.of(), List.of(),
                List.of(), null, List.of(step), actions, null, null, occurredAt);

        trace.startTurn(new TurnStart(
                turnId, event.chatId(), event.clientId(), TurnKind.DIALOG_EVENT, null, null, occurredAt));
        trace.saveStep(turnId, event.chatId(), new RecordedStep(step, null, List.of(reference)), occurredAt);
        trace.finishTurn(reply, occurredAt);
        states.save(event.chatId(), states.load(event.chatId()).withFound(List.of(reference)).withIntentChanged(intent));
        return reply;
    }

    private static Map<String, Object> arguments(DialogEventRequest event) {
        Map<String, Object> arguments = new LinkedHashMap<>();
        arguments.put(ARGUMENT_EVENT, event.type().name());
        arguments.put(ARGUMENT_INTENT_ID, event.paymentIntent().intentId());
        return arguments;
    }

    private String text(DialogEventType type, PaymentIntent intent) {
        Object[] payment = PaymentIntents.summaryArguments(intent);
        return switch (type) {
            case PAYMENT_CONFIRMED -> intent.bankReference() == null
                    ? messages.text("event.PAYMENT_CONFIRMED", payment)
                    : messages.text("event.PAYMENT_CONFIRMED", payment)
                            + " " + messages.text("event.PAYMENT_CONFIRMED.reference", intent.bankReference());
            case PAYMENT_CANCELLED -> messages.text("event.PAYMENT_CANCELLED", payment);
            case CONFIRMATION_EXPIRED -> messages.text("event.CONFIRMATION_EXPIRED", payment);
            case PAYMENT_SUPERSEDED -> messages.text("event.PAYMENT_SUPERSEDED", payment);
            case CONFIRMATION_FAILED -> messages.text(failureKey(intent.closeReason()), payment);
        };
    }

    private static String failureKey(@Nullable PaymentIntentCloseReason reason) {
        if (reason == PaymentIntentCloseReason.OTP_ATTEMPTS_EXHAUSTED) {
            return "event.CONFIRMATION_FAILED.OTP_ATTEMPTS_EXHAUSTED";
        }
        if (reason == PaymentIntentCloseReason.BANK_REJECTED) {
            return "event.CONFIRMATION_FAILED.BANK_REJECTED";
        }
        return "event.CONFIRMATION_FAILED";
    }
}
