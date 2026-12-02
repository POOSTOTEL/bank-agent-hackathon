package by.bankagent.facade.payment;

import java.time.Clock;
import java.util.Optional;

import by.bankagent.contracts.agent.AgentReply;
import by.bankagent.contracts.agent.ConversationRole;
import by.bankagent.contracts.agent.DialogEventRequest;
import by.bankagent.contracts.agent.DialogEventType;
import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.facade.FacadeTexts;
import by.bankagent.facade.agent.AgentGateway;
import by.bankagent.facade.chat.AgentMessageRecorder;
import by.bankagent.facade.chat.Chat;
import by.bankagent.facade.chat.ChatMessage;
import by.bankagent.facade.payment.IntentOutcome.Seen;
import by.bankagent.facade.payment.infra.IntentWatchStore;
import by.bankagent.platform.error.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Reports the outcome of a payment intent to the dialog: tells the agent and stores its message in
 * the chat. One intent produces one event, whichever request notices the outcome first.
 */
@Service
class IntentEventNotifier {

    private static final Logger log = LoggerFactory.getLogger(IntentEventNotifier.class);

    private static final String FALLBACK_TEXT_KEY_PREFIX = "event.";

    private final IntentWatchStore watch;
    private final AgentGateway agent;
    private final AgentMessageRecorder recorder;
    private final FacadeTexts texts;
    private final Clock clock;

    public IntentEventNotifier(
            IntentWatchStore watch, AgentGateway agent, AgentMessageRecorder recorder, FacadeTexts texts,
            Clock clock) {
        this.watch = watch;
        this.agent = agent;
        this.recorder = recorder;
        this.texts = texts;
        this.clock = clock;
    }

    /** Remembers an intent the agent has shown in the chat, to notice later that it expired or was replaced. */
    void watch(PaymentIntent intent, Chat chat) {
        watch.register(intent.intentId(), chat.chatId(), clock.instant());
    }

    /**
     * Reports the outcome of the intent if it has one and nobody has reported it yet.
     *
     * @return the message added to the chat by this call
     */
    Optional<ChatMessage> settle(PaymentIntent intent, Chat chat, Seen seen) {
        if (!IntentOutcome.isFinal(intent)) {
            watch(intent, chat);
            return Optional.empty();
        }
        Optional<DialogEventType> event = IntentOutcome.eventOf(intent, seen);
        if (event.isEmpty()) {
            closeSilently(intent, chat, seen);
            return Optional.empty();
        }
        boolean claimed = watch.settle(intent.intentId(), chat.chatId(), event.get(), clock.instant());
        return claimed ? Optional.of(report(event.get(), intent, chat)) : Optional.empty();
    }

    /**
     * An outcome that needs no message ends the watch only before a turn. A card request may run
     * while the cancellation from the card is still on its way back, and must not take its event.
     */
    private void closeSilently(PaymentIntent intent, Chat chat, Seen seen) {
        if (seen == Seen.BEFORE_TURN) {
            watch.settle(intent.intentId(), chat.chatId(), null, clock.instant());
        }
    }

    /** Stops watching an intent that no longer exists or whose outcome the dialog already knows. */
    void forget(String intentId, Chat chat) {
        watch.settle(intentId, chat.chatId(), null, clock.instant());
    }

    private ChatMessage report(DialogEventType type, PaymentIntent intent, Chat chat) {
        AgentReply reply;
        try {
            reply = agent.reportEvent(new DialogEventRequest(
                    chat.clientId(), chat.chatId().toString(), type, intent));
        } catch (ApiException failure) {
            // The event is not sent again: the agent may have received it. The chat still shows what happened.
            log.warn("Agent did not answer to the event {} of intent {}: {}", type, intent.intentId(),
                    failure.errorCode().code());
            return recorder.recordFailure(chat.chatId(), ConversationRole.SYSTEM_EVENT,
                    texts.text(FALLBACK_TEXT_KEY_PREFIX + type.name()), failure, null);
        }
        return recorder.record(chat.chatId(), ConversationRole.SYSTEM_EVENT, reply, null);
    }
}
