package by.bankagent.facade.session;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import by.bankagent.facade.FacadeErrorCode;
import by.bankagent.facade.FacadeProperties;
import by.bankagent.facade.session.infra.OccupancyStore;
import by.bankagent.platform.error.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * One person per demo client: a client a session has used within the idle timeout cannot be chosen by
 * another sign-in, and no more sessions than the limit are active at once. An idle session keeps its client
 * until someone else takes it.
 */
@Service
public class ClientOccupancy {

    private static final Logger log = LoggerFactory.getLogger(ClientOccupancy.class);

    private final OccupancyStore store;
    private final FacadeProperties.Occupancy settings;
    private final Clock clock;

    public ClientOccupancy(OccupancyStore store, FacadeProperties properties, Clock clock) {
        this.store = store;
        this.settings = properties.occupancy();
        this.clock = clock;
    }

    public List<Long> busyClients() {
        return store.activeClients(activeSince(clock.instant()));
    }

    /** Gives the client to the new session, or refuses with {@code CLIENT_BUSY} or {@code SESSION_LIMIT_REACHED}. */
    @Transactional
    public void occupy(SessionPrincipal principal) {
        store.lockSignIns();
        Instant now = clock.instant();
        List<Long> busy = store.activeClients(activeSince(now));
        if (busy.contains(principal.clientId())) {
            throw new ApiException(FacadeErrorCode.CLIENT_BUSY);
        }
        if (busy.size() >= settings.maxSessions()) {
            log.warn("Sign-in refused: {} sessions are active, the limit is {}", busy.size(), settings.maxSessions());
            throw new ApiException(FacadeErrorCode.SESSION_LIMIT_REACHED, settings.maxSessions());
        }
        if (!store.take(principal.clientId(), principal.sessionId(), now, activeSince(now))) {
            throw new ApiException(FacadeErrorCode.CLIENT_BUSY);
        }
        log.info("Client {} is occupied by a new session, {} sessions active", principal.clientId(), busy.size() + 1);
    }

    /** Records a request of the session; false when another session has taken its client since. */
    public boolean holds(SessionPrincipal principal) {
        return store.touch(principal.clientId(), principal.sessionId(), clock.instant());
    }

    public void release(SessionPrincipal principal) {
        store.release(principal.clientId(), principal.sessionId());
    }

    private Instant activeSince(Instant now) {
        return now.minus(settings.idleTimeout());
    }
}
