package by.bankagent.facade.chat.api;

import java.time.Instant;
import java.util.List;

import by.bankagent.contracts.agent.AnswerFact;
import by.bankagent.contracts.agent.ConversationRole;
import by.bankagent.contracts.agent.TurnStatus;
import by.bankagent.contracts.agent.TurnStep;
import by.bankagent.contracts.agent.UiAction;
import by.bankagent.contracts.audit.MessageChannel;
import by.bankagent.contracts.common.Assumption;
import by.bankagent.contracts.common.DataGap;
import by.bankagent.facade.chat.ChatMessage;
import by.bankagent.facade.chat.MessageDetails;
import by.bankagent.facade.chat.MessageError;
import org.jspecify.annotations.Nullable;

/** Schema {@code ChatMessage} of {@code facade.yaml}. */
public record ChatMessageResponse(
        String messageId,
        String chatId,
        ConversationRole role,
        @Nullable MessageChannel channel,
        String text,
        @Nullable TurnStatus status,
        List<AnswerFact> facts,
        List<Assumption> assumptions,
        List<DataGap> gaps,
        List<String> missing,
        @Nullable String clarificationReason,
        List<TurnStep> steps,
        List<UiAction> actions,
        @Nullable String turnId,
        @Nullable String modelProfile,
        @Nullable MessageError error,
        Instant createdAt) {

    public static ChatMessageResponse of(ChatMessage message) {
        MessageDetails details = message.details();
        return new ChatMessageResponse(
                message.messageId().toString(),
                message.chatId().toString(),
                message.role(),
                message.channel(),
                message.text(),
                message.status(),
                details.facts(),
                details.assumptions(),
                details.gaps(),
                details.missing(),
                details.clarificationReason(),
                details.steps(),
                details.actions(),
                message.turnId(),
                message.modelProfile(),
                details.error(),
                message.createdAt());
    }

    public static List<ChatMessageResponse> of(List<ChatMessage> messages) {
        return messages.stream().map(ChatMessageResponse::of).toList();
    }
}
