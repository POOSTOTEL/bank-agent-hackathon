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
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Table {@code chat}. */
@Repository
public class ChatStore {

    private static final String COLUMNS = "chat_id, client_id, title, created_at, updated_at";

    private final JdbcClient jdbc;

    public ChatStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(Chat chat) {
        jdbc.sql("""
                        insert into chat (chat_id, client_id, title, created_at, updated_at)
                        values (:chatId, :clientId, :title, :createdAt, :updatedAt)
                        """)
                .param("chatId", chat.chatId())
                .param("clientId", chat.clientId())
                .param("title", chat.title())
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
                instant(row, "created_at"),
                instant(row, "updated_at"));
    }
}
