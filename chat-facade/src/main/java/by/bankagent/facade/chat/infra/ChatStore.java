package by.bankagent.facade.chat.infra;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import by.bankagent.facade.chat.Chat;
import by.bankagent.facade.chat.TitleSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Table {@code chat}. */
@Repository
public class ChatStore {

    private static final String COLUMNS = "chat_id, client_id, title, title_source, created_at, updated_at";

    private final JdbcClient jdbc;

    public ChatStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(Chat chat) {
        jdbc.sql("""
                        insert into chat (chat_id, client_id, title, title_source, created_at, updated_at)
                        values (:chatId, :clientId, :title, :titleSource, :createdAt, :updatedAt)
                        """)
                .param("chatId", chat.chatId())
                .param("clientId", chat.clientId())
                .param("title", chat.title())
                .param("titleSource", chat.titleSource().name())
                .param("createdAt", timestamp(chat.createdAt()))
                .param("updatedAt", timestamp(chat.updatedAt()))
                .update();
    }

    /** The chat, if it exists and belongs to the client. */
    public Optional<Chat> find(UUID chatId, long clientId) {
        return jdbc.sql("select " + COLUMNS + " from chat where chat_id = :chatId and client_id = :clientId")
                .param("chatId", chatId)
                .param("clientId", clientId)
                .query(ChatStore::chat)
                .optional();
    }

    /** Chats of the client, the most recently updated first. */
    public List<Chat> latest(long clientId, int limit) {
        return jdbc.sql("select " + COLUMNS + """
                         from chat where client_id = :clientId
                        order by updated_at desc limit :limit
                        """)
                .param("clientId", clientId)
                .param("limit", limit)
                .query(ChatStore::chat)
                .list();
    }

    public void touch(UUID chatId, Instant updatedAt) {
        jdbc.sql("update chat set updated_at = :updatedAt where chat_id = :chatId")
                .param("updatedAt", timestamp(updatedAt))
                .param("chatId", chatId)
                .update();
    }

    /** Gives a chat that has no title of its own the beginning of its first message; any other chat is left as is. */
    public void titleFromFirstMessage(UUID chatId, String title) {
        jdbc.sql("""
                        update chat set title = :title, title_source = 'FIRST_MESSAGE'
                        where chat_id = :chatId and title_source = 'DEFAULT'
                        """)
                .param("title", title)
                .param("chatId", chatId)
                .update();
    }

    /**
     * Takes the one right to ask the model for the title of the chat.
     *
     * @return true for the single caller that got it; false when the model was already asked or the title is not
     *         the provisional one
     */
    public boolean claimModelTitle(UUID chatId) {
        return jdbc.sql("""
                        update chat set title_requested = true
                        where chat_id = :chatId and title_source = 'FIRST_MESSAGE' and not title_requested
                        """)
                .param("chatId", chatId)
                .update() == 1;
    }

    /** Replaces a provisional title; the condition keeps a title the user has chosen meanwhile. */
    public void titleFromModel(UUID chatId, String title) {
        jdbc.sql("""
                        update chat set title = :title, title_source = 'MODEL'
                        where chat_id = :chatId and title_source in ('DEFAULT', 'FIRST_MESSAGE')
                        """)
                .param("title", title)
                .param("chatId", chatId)
                .update();
    }

    static OffsetDateTime timestamp(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    static Instant instant(ResultSet row, String column) throws SQLException {
        return row.getObject(column, OffsetDateTime.class).toInstant();
    }

    private static Chat chat(ResultSet row, int rowNumber) throws SQLException {
        return new Chat(
                row.getObject("chat_id", UUID.class),
                row.getLong("client_id"),
                row.getString("title"),
                TitleSource.valueOf(row.getString("title_source")),
                instant(row, "created_at"),
                instant(row, "updated_at"));
    }
}
