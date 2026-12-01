package by.bankagent.contracts.agent;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;

/**
 * One user message to process. The bank user comes in the header {@code X-User-Id}, the language of
 * the answer in {@code Accept-Language}.
 *
 * @param text         the user's message, typed or recognized from speech
 * @param modelProfile model profile to run the turn on; the default profile when null
 * @param history      previous messages of the chat, oldest first, without {@code text}; null is read as empty
 */
public record TurnRequest(
        @NotNull Long clientId,
        @NotBlank String chatId,
        @NotBlank String text,
        @Nullable String modelProfile,
        List<@Valid ConversationMessage> history) {

    public TurnRequest {
        history = history == null ? List.of() : List.copyOf(history);
    }
}
