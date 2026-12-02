package by.bankagent.facade.chat.infra;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import by.bankagent.contracts.agent.ConversationRole;
import by.bankagent.contracts.agent.TurnStatus;
import by.bankagent.contracts.audit.MessageChannel;
import by.bankagent.facade.chat.ChatMessage;
import by.bankagent.facade.chat.MessageCursor;
import by.bankagent.facade.chat.MessageDetails;
import by.bankagent.facade.chat.MessagePage;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.json.JsonMapper;

/** Table {@code chat_message}: partitioned by month, read through the index {@code (chat_id, created_at desc, seq desc)}. */
@Repository
public class MessageStore {

    private static final String SELECT = """
            select message_id, chat_id, created_at, seq, role, channel, text, status, turn_id, model_profile, details
              from chat_message
            """;
    private static final String NEWEST_FIRST = " order by created_at desc, seq desc limit :limit";

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public MessageStore(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    /** The partition of the message's month has to exist: see {@link MessagePartitions}. */
    public void insert(ChatMessage message) {
        jdbc.sql("""
                        insert into chat_message
                            (message_id, chat_id, created_at, role, channel, text, status, turn_id, model_profile, details)
                        values (:messageId, :chatId, :createdAt, :role, :channel, :text, :status, :turnId, :modelProfile,
                                cast(:details as jsonb))
                        """)
                .param("messageId", message.messageId())
                .param("chatId", message.chatId())
                .param("createdAt", ChatStore.timestamp(message.createdAt()))
                .param("role", message.role().name())
                .param("channel", name(message.channel()))
                .param("text", message.text())
                .param("status", name(message.status()))
                .param("turnId", message.turnId())
                .param("modelProfile", message.modelProfile())
                .param("details", detailsJson(message.details()))
                .update();
    }

    /**
     * Up to {@code limit} messages older than the cursor, or the latest ones without it.
     *
     * @param before position returned with the previous page
     */
    public MessagePage page(UUID chatId, @Nullable MessageCursor before, int limit) {
        List<Row> newestFirst = before == null ? latestRows(chatId, limit + 1) : rowsBefore(chatId, before, limit + 1);
        boolean hasOlder = newestFirst.size() > limit;
        List<Row> pageRows = hasOlder ? newestFirst.subList(0, limit) : newestFirst;
        Optional<MessageCursor> nextBefore = hasOlder
                ? Optional.of(pageRows.get(pageRows.size() - 1).cursor())
                : Optional.empty();
        return new MessagePage(chronological(pageRows), nextBefore);
    }

    /** Text of the first message the user wrote in the chat. */
    public Optional<String> firstUserText(UUID chatId) {
        return jdbc.sql("""
                        select text from chat_message where chat_id = :chatId and role = 'USER'
                        order by created_at, seq limit 1
                        """)
                .param("chatId", chatId)
                .query(String.class)
                .optional();
    }

    /** The latest {@code count} messages of the chat in chronological order. */
    public List<ChatMessage> latest(UUID chatId, int count) {
        return chronological(latestRows(chatId, count));
    }

    private List<Row> latestRows(UUID chatId, int limit) {
        return jdbc.sql(SELECT + " where chat_id = :chatId" + NEWEST_FIRST)
                .param("chatId", chatId)
                .param("limit", limit)
                .query(this::row)
                .list();
    }

    private List<Row> rowsBefore(UUID chatId, MessageCursor before, int limit) {
        return jdbc.sql(SELECT + " where chat_id = :chatId and (created_at, seq) < (:createdAt, :seq)" + NEWEST_FIRST)
                .param("chatId", chatId)
                .param("createdAt", ChatStore.timestamp(before.createdAt()))
                .param("seq", before.sequence())
                .param("limit", limit)
                .query(this::row)
                .list();
    }

    private static List<ChatMessage> chronological(List<Row> newestFirst) {
        List<ChatMessage> messages = new ArrayList<>(newestFirst.size());
        for (int index = newestFirst.size() - 1; index >= 0; index--) {
            messages.add(newestFirst.get(index).message());
        }
        return messages;
    }

    private Row row(ResultSet row, int rowNumber) throws SQLException {
        String details = row.getString("details");
        ChatMessage message = new ChatMessage(
                row.getObject("message_id", UUID.class),
                row.getObject("chat_id", UUID.class),
                ConversationRole.valueOf(row.getString("role")),
                Optional.ofNullable(row.getString("channel")).map(MessageChannel::valueOf).orElse(null),
                row.getString("text"),
                Optional.ofNullable(row.getString("status")).map(TurnStatus::valueOf).orElse(null),
                details == null ? MessageDetails.NONE : json.readValue(details, MessageDetails.class),
                row.getString("turn_id"),
                row.getString("model_profile"),
                ChatStore.instant(row, "created_at"));
        return new Row(message, row.getLong("seq"));
    }

    private @Nullable String detailsJson(MessageDetails details) {
        return details.equals(MessageDetails.NONE) ? null : json.writeValueAsString(details);
    }

    private static @Nullable String name(@Nullable Enum<?> value) {
        return value == null ? null : value.name();
    }

    private record Row(ChatMessage message, long sequence) {

        MessageCursor cursor() {
            return new MessageCursor(message.createdAt(), sequence);
        }
    }
}
