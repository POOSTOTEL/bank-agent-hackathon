package by.bankagent.facade.chat;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.UUID;
import java.util.stream.Stream;

import by.bankagent.contracts.agent.AgentErrorCode;
import by.bankagent.contracts.agent.AgentReply;
import by.bankagent.contracts.agent.ConversationRole;
import by.bankagent.contracts.agent.TurnStatus;
import by.bankagent.contracts.agent.UiAction;
import by.bankagent.contracts.audit.AgentReplyPayload;
import by.bankagent.contracts.audit.AuditEventType;
import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.contracts.common.ErrorCode;
import by.bankagent.contracts.forecast.ForecastErrorCode;
import by.bankagent.contracts.llm.LlmErrorCode;
import by.bankagent.contracts.payment.PaymentErrorCode;
import by.bankagent.facade.FacadeTexts;
import by.bankagent.platform.audit.AuditPublisher;
import by.bankagent.platform.context.CallContext;
import by.bankagent.platform.error.ApiException;
import by.bankagent.platform.error.ErrorMessages;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Turns what the agent answered, or the fact that it did not, into a stored chat message and an
 * {@code AGENT_REPLY} audit event. A failure is a message too: the user never gets silence.
 */
@Service
public class AgentMessageRecorder {

    private static final Logger log = LoggerFactory.getLogger(AgentMessageRecorder.class);

    private final ChatTranscript transcript;
    private final AuditPublisher audit;
    private final ErrorMessages errorMessages;
    private final Clock clock;

    public AgentMessageRecorder(
            ChatTranscript transcript, AuditPublisher audit, ErrorMessages errorMessages, Clock clock) {
        this.transcript = transcript;
        this.audit = audit;
        this.errorMessages = errorMessages;
        this.clock = clock;
    }

    /**
     * @param role             {@code AGENT} for the answer to a turn, {@code SYSTEM_EVENT} for a dialog event
     * @param requestedProfile model profile the user asked for; used when the reply names none
     */
    public ChatMessage record(UUID chatId, ConversationRole role, AgentReply reply, @Nullable String requestedProfile) {
        bindTurn(reply.turnId());
        String modelProfile = reply.modelProfile() != null ? reply.modelProfile() : requestedProfile;
        MessageDetails details = MessageDetails.of(reply, failureOf(reply));
        return store(new ChatMessage(UUID.randomUUID(), chatId, role, null, reply.text(), reply.status(), details,
                reply.turnId(), modelProfile, now()));
    }

    /**
     * Records that the agent could not be asked.
     *
     * @param text what the user reads instead of the agent's answer
     */
    public ChatMessage recordFailure(
            UUID chatId, ConversationRole role, String text, ApiException failure, @Nullable String requestedProfile) {
        ErrorCode code = failure.errorCode();
        MessageError error = new MessageError(
                code.code(), errorMessages.detail(failure, FacadeTexts.requestLocale()), code.retryable());
        return store(new ChatMessage(UUID.randomUUID(), chatId, role, null, text, TurnStatus.FAILED,
                MessageDetails.failure(error), null, requestedProfile, now()));
    }

    /** Text of the error in the language of the request, as the user should read it. */
    public String userText(ApiException failure) {
        return errorMessages.detail(failure, FacadeTexts.requestLocale());
    }

    private ChatMessage store(ChatMessage message) {
        transcript.append(message);
        MessageDetails details = message.details();
        audit.publish(AuditEventType.AGENT_REPLY, new AgentReplyPayload(
                message.messageId().toString(),
                message.status(),
                message.text(),
                details.facts().size(),
                details.assumptions().size(),
                details.gaps().size(),
                details.steps().size(),
                details.actions().stream().map(UiAction::type).toList(),
                message.modelProfile(),
                details.error() == null ? null : details.error().code()));
        return message;
    }

    /** Makes the audit event carry the turn; an identifier the call context refuses is left out of it. */
    private static void bindTurn(String turnId) {
        try {
            CallContext.bindTurn(turnId);
        } catch (IllegalArgumentException unusable) {
            log.warn("Agent reply has a turn id that cannot be put into the call context", unusable);
        }
    }

    private static @Nullable MessageError failureOf(AgentReply reply) {
        if (reply.status() != TurnStatus.FAILED) {
            return null;
        }
        String code = reply.errorCode() != null ? reply.errorCode() : CommonErrorCode.INTERNAL_ERROR.code();
        return new MessageError(code, reply.text(), isRetryable(code));
    }

    /** The reply carries only the code of the error; whether a retry may help is known from the contract enums. */
    private static boolean isRetryable(String code) {
        return Stream.<ErrorCode[]>of(CommonErrorCode.values(), LlmErrorCode.values(), PaymentErrorCode.values(),
                        AgentErrorCode.values(), ForecastErrorCode.values())
                .flatMap(Arrays::stream)
                .anyMatch(known -> known.code().equals(code) && known.retryable());
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
