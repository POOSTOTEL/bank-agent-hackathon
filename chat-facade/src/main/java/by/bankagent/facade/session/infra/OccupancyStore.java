package by.bankagent.facade.session.infra;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Table {@code client_occupancy}: one row per demo client, naming the session that works with it. */
@Repository
public class OccupancyStore {

    /** Key of the transaction-scoped advisory lock that serializes sign-ins. */
    private static final long SIGN_IN_LOCK = 0x6f63637570616e63L;

    private final JdbcClient jdbc;

    public OccupancyStore(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Holds until the end of the transaction, so concurrent sign-ins see each other's sessions. */
    public void lockSignIns() {
        jdbc.sql("select pg_advisory_xact_lock(:key)").param("key", SIGN_IN_LOCK).query().singleValue();
    }

    /** Clients whose session made a request after {@code activeSince}. */
    public List<Long> activeClients(Instant activeSince) {
        return jdbc.sql("select client_id from client_occupancy where last_seen_at > :activeSince order by client_id")
                .param("activeSince", timestamp(activeSince))
                .query(Long.class)
                .list();
    }

    /** Gives the client to the session unless another active session holds it; true when given. */
    public boolean take(long clientId, UUID sessionId, Instant now, Instant activeSince) {
        return jdbc.sql("""
                        insert into client_occupancy (client_id, session_id, started_at, last_seen_at)
                        values (:clientId, :sessionId, :now, :now)
                        on conflict (client_id) do update
                           set session_id = excluded.session_id, started_at = excluded.started_at,
                               last_seen_at = excluded.last_seen_at
                         where client_occupancy.last_seen_at <= :activeSince
                        """)
                .param("clientId", clientId)
                .param("sessionId", sessionId)
                .param("now", timestamp(now))
                .param("activeSince", timestamp(activeSince))
                .update() == 1;
    }

    /** Records a request of the session; false when the client is held by another session now. */
    public boolean touch(long clientId, UUID sessionId, Instant now) {
        return jdbc.sql("update client_occupancy set last_seen_at = :now where client_id = :clientId and session_id = :sessionId")
                .param("now", timestamp(now))
                .param("clientId", clientId)
                .param("sessionId", sessionId)
                .update() == 1;
    }

    public void release(long clientId, UUID sessionId) {
        jdbc.sql("delete from client_occupancy where client_id = :clientId and session_id = :sessionId")
                .param("clientId", clientId)
                .param("sessionId", sessionId)
                .update();
    }

    private static OffsetDateTime timestamp(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
