package by.bankagent.facade.conversation;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.List;

import by.bankagent.contracts.agent.AgentReply;
import by.bankagent.contracts.agent.ConversationMessage;
import by.bankagent.contracts.agent.ConversationRole;
import by.bankagent.contracts.agent.TurnRequest;
import by.bankagent.contracts.agent.TurnStatus;
import by.bankagent.contracts.audit.AuditEventType;
import by.bankagent.contracts.audit.MessageChannel;
import by.bankagent.contracts.audit.UserMessagePayload;
import by.bankagent.facade.agent.AgentGateway;
import by.bankagent.facade.chat.AgentMessageRecorder;
import by.bankagent.facade.chat.Chat;
import by.bankagent.facade.chat.ChatMessage;
import by.bankagent.facade.chat.ChatService;
import by.bankagent.facade.chat.ChatTranscript;
import by.bankagent.facade.payment.PaymentIntentService;
import by.bankagent.platform.audit.AuditPublisher;
import by.bankagent.platform.context.CallContext;
import by.bankagent.platform.error.ApiException;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * One turn of a chat: the user's message is stored, the agent is asked with the recent context, and
 * its answer is stored. The user's message survives any failure of the agent.
 */
@Service
public class ConversationService {

    private static final Logger log = LoggerFactory.getLogger(ConversationService.class);

    private final ChatService chats;
    private final ChatTranscript transcript;
    private final PaymentIntentService intents;
    private final AgentGateway agent;
    private final AgentMessageRecorder recorder;
    private final AuditPublisher audit;
    private final Clock clock;

    public ConversationService(
            ChatService chats, ChatTranscript transcript, PaymentIntentService intents, AgentGateway agent,
            AgentMessageRecorder recorder, AuditPublisher audit, Clock clock) {
        this.chats = chats;
        this.transcript = transcript;
        this.intents = intents;
        this.agent = agent;
        this.recorder = recorder;
        this.audit = audit;
        this.clock = clock;
    }

    /**
     * @param chat         a chat of the client the request is made for
     * @param text         what the user typed or said
     * @param modelProfile model profile to run the turn on; the default one when null
     */
    public Exchange exchange(Chat chat, String text, MessageChannel channel, @Nullable String modelProfile) {
        CallContext.bindChat(chat.chatId().toString());
        List<ChatMessage> eventMessages = intents.settleWatchedIntents(chat);
        List<ConversationMessage> history = transcript.recentContext(chat.chatId());

        ChatMessage userMessage = transcript.append(ChatMessage.fromUser(
                chat.chatId(), text, channel, clock.instant().truncatedTo(ChronoUnit.MICROS)));
        audit.publish(AuditEventType.USER_MESSAGE,
                new UserMessagePayload(userMessage.messageId().toString(), text, channel));

        TurnRequest turn = new TurnRequest(chat.clientId(), chat.chatId().toString(), text, modelProfile, history);
        ChatMessage agentMessage = askAgent(chat, turn);
        if (agentMessage.status() != TurnStatus.FAILED) {
            chats.requestModelTitle(chat.chatId(), agentMessage.text(), modelProfile);
        }
        return new Exchange(eventMessages, userMessage, agentMessage);
    }

    private ChatMessage askAgent(Chat chat, TurnRequest turn) {
        AgentReply reply;
        try {
            reply = agent.runTurn(turn);
        } catch (ApiException failure) {
            log.warn("Turn in chat {} failed: {}", chat.chatId(), failure.errorCode().code());
            return recorder.recordFailure(chat.chatId(), ConversationRole.AGENT, recorder.userText(failure), failure,
                    turn.modelProfile());
        }
        intents.watchShownIntents(chat, reply.actions());
        return recorder.record(chat.chatId(), ConversationRole.AGENT, reply, turn.modelProfile());
    }

    /**
     * @param eventMessages messages about payment intents noticed before the turn; they precede the user's message
     */
    public record Exchange(List<ChatMessage> eventMessages, ChatMessage userMessage, ChatMessage agentMessage) {

        public Exchange {
            eventMessages = List.copyOf(eventMessages);
        }
    }
}
