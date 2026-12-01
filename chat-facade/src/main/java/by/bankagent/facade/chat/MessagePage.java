package by.bankagent.facade.chat;

import java.util.List;
import java.util.Optional;

/**
 * A page of the history of a chat.
 *
 * @param items      messages in chronological order
 * @param nextBefore cursor of the older messages; empty when there are none
 */
public record MessagePage(List<ChatMessage> items, Optional<MessageCursor> nextBefore) {

    public MessagePage {
        items = List.copyOf(items);
    }
}
