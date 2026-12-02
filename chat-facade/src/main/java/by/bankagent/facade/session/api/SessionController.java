package by.bankagent.facade.session.api;

import java.time.Instant;
import java.util.List;

import by.bankagent.contracts.bankadapter.ClientProfile;
import by.bankagent.contracts.bankadapter.ClientType;
import by.bankagent.facade.session.SessionPrincipal;
import by.bankagent.facade.session.SessionService;
import by.bankagent.facade.session.SessionService.Session;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class SessionController {

    private final SessionService sessions;

    SessionController(SessionService sessions) {
        this.sessions = sessions;
    }

    @GetMapping("/demo/clients")
    DemoClientList demoClients() {
        return new DemoClientList(sessions.demoClients().stream().map(DemoClient::of).toList());
    }

    @PostMapping("/sessions")
    @ResponseStatus(HttpStatus.CREATED)
    SessionResponse createSession(@Valid @RequestBody CreateSessionRequest request) {
        return SessionResponse.of(sessions.open(request.clientId()));
    }

    @DeleteMapping("/sessions/current")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void closeSession(SessionPrincipal principal) {
        sessions.close(principal);
    }

    record DemoClientList(List<DemoClient> items) {
    }

    record DemoClient(
            long clientId, String name, String unp, @Nullable ClientType type, int accountCount, boolean busy) {

        static DemoClient of(SessionService.DemoClient client) {
            ClientProfile profile = client.profile();
            return new DemoClient(profile.clientId(), profile.name(), profile.unp(), profile.type(),
                    profile.accounts().size(), client.busy());
        }
    }

    record CreateSessionRequest(@NotNull Long clientId) {
    }

    record SessionResponse(String token, long clientId, long userId, String clientName, Instant expiresAt) {

        static SessionResponse of(Session session) {
            return new SessionResponse(session.token(), session.principal().clientId(),
                    session.principal().userId(), session.clientName(), session.expiresAt());
        }
    }
}
