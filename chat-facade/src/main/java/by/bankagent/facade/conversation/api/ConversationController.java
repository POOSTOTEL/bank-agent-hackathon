package by.bankagent.facade.conversation.api;

import java.io.IOException;
import java.util.List;

import by.bankagent.contracts.audit.MessageChannel;
import by.bankagent.facade.chat.ChatService;
import by.bankagent.facade.chat.api.ChatMessageResponse;
import by.bankagent.facade.conversation.ConversationService;
import by.bankagent.facade.conversation.ConversationService.Exchange;
import by.bankagent.facade.conversation.VoiceService;
import by.bankagent.facade.session.SessionPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/chats/{chatId}")
class ConversationController {

    private static final int MAX_TEXT_LENGTH = 4000;

    private final ChatService chats;
    private final ConversationService conversation;
    private final VoiceService voice;

    ConversationController(ChatService chats, ConversationService conversation, VoiceService voice) {
        this.chats = chats;
        this.conversation = conversation;
        this.voice = voice;
    }

    @PostMapping("/messages")
    MessageExchangeResponse sendMessage(
            SessionPrincipal principal, @PathVariable String chatId, @Valid @RequestBody SendMessageRequest request) {
        return MessageExchangeResponse.of(conversation.exchange(
                chats.require(principal.clientId(), chatId), request.text(), MessageChannel.TEXT,
                request.modelProfile()));
    }

    /** The body is read as a stream by the service: declaring it as a parameter would buffer the recording. */
    @PostMapping(path = "/voice", consumes = "audio/*")
    VoiceExchangeResponse sendVoice(
            SessionPrincipal principal,
            @PathVariable String chatId,
            @RequestParam(required = false) @Nullable String modelProfile,
            @RequestHeader(HttpHeaders.CONTENT_TYPE) MediaType contentType,
            HttpServletRequest request) throws IOException {
        return VoiceExchangeResponse.of(voice.exchange(
                chats.require(principal.clientId(), chatId), contentType, request.getInputStream(),
                request.getContentLengthLong(), modelProfile));
    }

    record SendMessageRequest(@NotBlank @Size(max = MAX_TEXT_LENGTH) String text, @Nullable String modelProfile) {
    }

    record MessageExchangeResponse(
            List<ChatMessageResponse> eventMessages, ChatMessageResponse userMessage, ChatMessageResponse agentMessage) {

        static MessageExchangeResponse of(Exchange exchange) {
            return new MessageExchangeResponse(
                    ChatMessageResponse.of(exchange.eventMessages()),
                    ChatMessageResponse.of(exchange.userMessage()),
                    ChatMessageResponse.of(exchange.agentMessage()));
        }
    }

    record VoiceExchangeResponse(
            String transcript, List<ChatMessageResponse> eventMessages, ChatMessageResponse userMessage,
            ChatMessageResponse agentMessage) {

        static VoiceExchangeResponse of(Exchange exchange) {
            return new VoiceExchangeResponse(
                    exchange.userMessage().text(),
                    ChatMessageResponse.of(exchange.eventMessages()),
                    ChatMessageResponse.of(exchange.userMessage()),
                    ChatMessageResponse.of(exchange.agentMessage()));
        }
    }
}
