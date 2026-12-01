package by.bankagent.facade.payment.infra;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import by.bankagent.contracts.agent.DialogEventType;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Table {@code payment_intent_watch}: the intents of a chat whose outcome has not been reported to the
 * dialog yet, and the record of who reported it.
 */
@Repository
public class IntentWatchStore {

    private static final int OPEN_INTENTS_LIMIT = 20;

    private final JdbcClient jdbc;

    public IntentWatchStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Starts watching an intent; an intent already known is left as it is. */
    public void register(String intentId, UUID chatId, Instant at) {
        jdbc.sql("""
                        insert into payment_intent_watch (intent_id, chat_id, registered_at)
                        values (:intentId, :chatId, :at)
                        on conflict (intent_id) do nothing
                        """)
                .param("intentId", intentId)
                .param("chatId", chatId)
                .param("at", at.atOffset(ZoneOffset.UTC))
                .update();
    }

    /** Intents of the chat whose outcome is still unknown to the dialog, oldest first. */
    public List<String> openIntentIds(UUID chatId) {
        return jdbc.sql("""
                        select intent_id from payment_intent_watch
                         where chat_id = :chatId and settled_at is null
                         order by registered_at limit :limit
                        """)
                .param("chatId", chatId)
                .param("limit", OPEN_INTENTS_LIMIT)
                .query(String.class)
                .list();
    }

    /**
     * Closes the intent for the dialog. Of all concurrent calls for one intent exactly one gets
     * {@code true}: only that caller may report the event.
     *
     * @param event the event to report; null when the outcome needs no message
     */
    public boolean settle(String intentId, UUID chatId, @Nullable DialogEventType event, Instant at) {
        int settledRows = jdbc.sql("""
                        insert into payment_intent_watch (intent_id, chat_id, registered_at, settled_at, dialog_event)
                        values (:intentId, :chatId, :at, :at, :event)
                        on conflict (intent_id) do update
                           set settled_at = excluded.settled_at, dialog_event = excluded.dialog_event
                         where payment_intent_watch.settled_at is null
                        """)
                .param("intentId", intentId)
                .param("chatId", chatId)
                .param("at", at.atOffset(ZoneOffset.UTC))
                .param("event", event == null ? null : event.name())
                .update();
        return settledRows == 1;
    }
}
