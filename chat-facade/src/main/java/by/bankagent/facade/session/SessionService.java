package by.bankagent.facade.session;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import by.bankagent.contracts.bankadapter.ClientProfile;
import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.facade.FacadeProperties;
import by.bankagent.facade.bank.BankAdapterClient;
import by.bankagent.platform.context.CallContext;
import by.bankagent.platform.error.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Demo sign-in: the clients to choose from and a signed session token for the chosen one. */
@Service
public class SessionService {

    private static final Logger log = LoggerFactory.getLogger(SessionService.class);

    private final FacadeProperties properties;
    private final BankAdapterClient bankAdapter;
    private final SessionTokenCodec tokens;
    private final ClientOccupancy occupancy;
    private final Clock clock;

    public SessionService(FacadeProperties properties, BankAdapterClient bankAdapter, SessionTokenCodec tokens,
            ClientOccupancy occupancy, Clock clock) {
        this.properties = properties;
        this.bankAdapter = bankAdapter;
        this.tokens = tokens;
        this.occupancy = occupancy;
        this.clock = clock;
    }

    /** Profiles of the configured demo clients; a client the bank does not know is left out. */
    public List<DemoClient> demoClients() {
        List<Long> busy = occupancy.busyClients();
        List<DemoClient> clients = new ArrayList<>();
        for (long clientId : properties.demoClientIds()) {
            try {
                clients.add(new DemoClient(profileOf(clientId), busy.contains(clientId)));
            } catch (ApiException failure) {
                if (!failure.hasCode(CommonErrorCode.CLIENT_NOT_FOUND)) {
                    throw failure;
                }
                log.warn("Demo client {} is not known to the bank and is not offered for sign-in", clientId);
            }
        }
        return clients;
    }

    public Session open(long clientId) {
        if (!properties.demoClientIds().contains(clientId)) {
            throw new ApiException(CommonErrorCode.CLIENT_NOT_FOUND);
        }
        ClientProfile profile = profileOf(clientId);
        SessionPrincipal principal = new SessionPrincipal(clientId, properties.demoUserId(), UUID.randomUUID());
        occupancy.occupy(principal);
        Instant expiresAt = clock.instant().plus(properties.sessionTtl()).truncatedTo(ChronoUnit.SECONDS);
        return new Session(tokens.issue(principal, expiresAt), principal, profile.name(), expiresAt);
    }

    private ClientProfile profileOf(long clientId) {
        // The profile is read on behalf of this client: the internal call carries it as X-Client-Id.
        CallContext.bindClient(clientId, properties.demoUserId());
        return bankAdapter.profile(clientId);
    }

    /** Frees the client of the session for the next sign-in. */
    public void close(SessionPrincipal principal) {
        occupancy.release(principal);
    }

    /** @param busy another session works with the client now, so it cannot be chosen */
    public record DemoClient(ClientProfile profile, boolean busy) {
    }

    /** An opened session. */
    public record Session(String token, SessionPrincipal principal, String clientName, Instant expiresAt) {
    }
}
