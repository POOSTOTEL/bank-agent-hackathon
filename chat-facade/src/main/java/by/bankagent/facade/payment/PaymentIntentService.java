package by.bankagent.facade.payment;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import by.bankagent.contracts.agent.UiAction;
import by.bankagent.contracts.agent.UiActionType;
import by.bankagent.contracts.payment.ConfirmPaymentRequest;
import by.bankagent.contracts.payment.PaymentErrorCode;
import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.contracts.payment.PaymentIntentStatus;
import by.bankagent.facade.chat.Chat;
import by.bankagent.facade.chat.ChatMessage;
import by.bankagent.facade.chat.ChatService;
import by.bankagent.facade.payment.IntentOutcome.Seen;
import by.bankagent.facade.payment.infra.IntentWatchStore;
import by.bankagent.facade.session.SessionPrincipal;
import by.bankagent.platform.context.CallContext;
import by.bankagent.platform.error.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Payment intents as the UI sees them. The decisions are made by {@code payment-processor}; the facade
 * checks the owner, passes the confirmation or cancellation on and reports the outcome to the dialog.
 */
@Service
public class PaymentIntentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentIntentService.class);

    private final PaymentProcessorClient payments;
    private final ChatService chats;
    private final IntentWatchStore watch;
    private final IntentEventNotifier notifier;

    public PaymentIntentService(
            PaymentProcessorClient payments, ChatService chats, IntentWatchStore watch,
            IntentEventNotifier notifier) {
        this.payments = payments;
        this.chats = chats;
        this.watch = watch;
        this.notifier = notifier;
    }

    public IntentState get(SessionPrincipal principal, String intentId) {
        OwnedIntent owned = requireOwned(principal, intentId);
        return state(owned.intent(), owned.chat(), Seen.ON_CARD_REQUEST);
    }

    /**
     * Confirms the payment with the one-time password the user typed in the OTP dialog. This is the
     * only way a document gets signed.
     */
    public IntentState confirm(SessionPrincipal principal, String intentId, ConfirmPaymentRequest request) {
        OwnedIntent owned = requireOwned(principal, intentId);
        return state(payments.confirm(intentId, request), owned.chat(), Seen.ON_CARD_REQUEST);
    }

    public IntentState cancel(SessionPrincipal principal, String intentId) {
        OwnedIntent owned = requireOwned(principal, intentId);
        return state(payments.cancel(intentId), owned.chat(), Seen.ON_CARD_CANCEL);
    }

    /**
     * Starts watching the intents the agent has just shown in the chat. An intent the turn itself has cancelled
     * or replaced ({@code UPDATE_PAYMENT_STATUS}) is closed for the dialog without a message: the agent's answer
     * already says what happened to it. Any other update leaves the watch as it is.
     */
    public void watchShownIntents(Chat chat, List<UiAction> actions) {
        for (UiAction action : actions) {
            if (action.type() != UiActionType.UPDATE_PAYMENT_STATUS) {
                notifier.watch(action.paymentIntent(), chat);
            } else if (action.paymentIntent().status() == PaymentIntentStatus.CANCELLED) {
                notifier.forget(action.paymentIntent().intentId(), chat);
            }
        }
    }

    /**
     * Checks the watched intents of the chat and reports those that expired, were replaced or failed
     * since the last look. An intent that cannot be read now is checked again next time.
     *
     * @return the messages added to the chat
     */
    public List<ChatMessage> settleWatchedIntents(Chat chat) {
        List<ChatMessage> eventMessages = new ArrayList<>();
        for (String intentId : watch.openIntentIds(chat.chatId())) {
            read(intentId, chat)
                    .flatMap(intent -> notifier.settle(intent, chat, Seen.BEFORE_TURN))
                    .ifPresent(eventMessages::add);
        }
        return eventMessages;
    }

    private Optional<PaymentIntent> read(String intentId, Chat chat) {
        try {
            return Optional.of(payments.intent(intentId));
        } catch (ApiException failure) {
            if (failure.hasCode(PaymentErrorCode.INTENT_NOT_FOUND)) {
                notifier.forget(intentId, chat);
            } else {
                log.warn("Intent {} could not be checked before the turn: {}", intentId, failure.errorCode().code());
            }
            return Optional.empty();
        }
    }

    private IntentState state(PaymentIntent intent, Chat chat, Seen seen) {
        return new IntentState(intent, notifier.settle(intent, chat, seen).stream().toList());
    }

    /** An intent of another client, or of a chat the facade does not know, is reported as a missing one. */
    private OwnedIntent requireOwned(SessionPrincipal principal, String intentId) {
        PaymentIntent intent = payments.intent(intentId);
        if (intent.clientId() != principal.clientId()) {
            throw new ApiException(PaymentErrorCode.INTENT_NOT_FOUND);
        }
        Chat chat = chats.find(principal.clientId(), intent.chatId())
                .orElseThrow(() -> new ApiException(PaymentErrorCode.INTENT_NOT_FOUND));
        CallContext.bindChat(chat.chatId().toString());
        return new OwnedIntent(intent, chat);
    }

    /**
     * @param eventMessages messages this call added to the chat
     */
    public record IntentState(PaymentIntent intent, List<ChatMessage> eventMessages) {

        public IntentState {
            eventMessages = List.copyOf(eventMessages);
        }
    }

    private record OwnedIntent(PaymentIntent intent, Chat chat) {
    }
}
