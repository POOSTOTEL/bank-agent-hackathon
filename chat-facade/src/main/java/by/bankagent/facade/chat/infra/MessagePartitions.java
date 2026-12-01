package by.bankagent.facade.chat.infra;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Creates the monthly partitions of {@code chat_message} on demand through the database function
 * {@code ensure_chat_message_partition}. A month is checked once per service instance.
 */
@Component
public class MessagePartitions {

    private final JdbcClient jdbc;
    private final Set<YearMonth> ensured = ConcurrentHashMap.newKeySet();

    public MessagePartitions(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Must be called outside the transaction of the insert: a rollback would otherwise remove the
     * partition this instance already remembers as existing.
     */
    public void ensureFor(Instant createdAt) {
        YearMonth month = YearMonth.from(createdAt.atOffset(ZoneOffset.UTC));
        if (ensured.contains(month)) {
            return;
        }
        jdbc.sql("select ensure_chat_message_partition(:monthStart)")
                .param("monthStart", month.atDay(1))
                .query((row, rowNumber) -> month)
                .list();
        ensured.add(month);
    }
}
