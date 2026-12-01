package by.bankagent.facade.chat.api;

import java.time.Instant;
import java.util.List;

import by.bankagent.facade.chat.Chat;
import by.bankagent.facade.chat.ChatService;
import by.bankagent.facade.chat.MessageCursor;
import by.bankagent.facade.chat.MessagePage;
import by.bankagent.facade.session.SessionPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/chats")
class ChatController {

    private static final int MAX_TITLE_LENGTH = 200;
    private static final int MAX_PAGE_SIZE = 100;
    private static final String DEFAULT_PAGE_SIZE = "30";

    private final ChatService chats;

    ChatController(ChatService chats) {
        this.chats = chats;
    }

    @GetMapping
    ChatList list(SessionPrincipal principal) {
        return new ChatList(chats.list(principal.clientId()).stream().map(ChatResponse::of).toList());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ChatResponse create(SessionPrincipal principal, @Valid @RequestBody(required = false) @Nullable CreateChatRequest request) {
        return ChatResponse.of(chats.create(principal.clientId(), request == null ? null : request.title()));
    }

    @GetMapping("/{chatId}/messages")
    MessagePageResponse history(
            SessionPrincipal principal,
            @PathVariable String chatId,
            @RequestParam(required = false) @Nullable String before,
            @RequestParam(defaultValue = DEFAULT_PAGE_SIZE) @Min(1) @Max(MAX_PAGE_SIZE) int limit) {
        return MessagePageResponse.of(chats.history(principal.clientId(), chatId, before, limit));
    }

    record ChatList(List<ChatResponse> items) {
    }

    record ChatResponse(String chatId, String title, Instant createdAt, Instant updatedAt) {

        static ChatResponse of(Chat chat) {
            return new ChatResponse(chat.chatId().toString(), chat.title(), chat.createdAt(), chat.updatedAt());
        }
    }

    record CreateChatRequest(@Nullable @Size(max = MAX_TITLE_LENGTH) String title) {
    }

    record MessagePageResponse(List<ChatMessageResponse> items, @Nullable String nextBefore) {

        static MessagePageResponse of(MessagePage page) {
            return new MessagePageResponse(
                    ChatMessageResponse.of(page.items()), page.nextBefore().map(MessageCursor::encode).orElse(null));
        }
    }
}
