package by.bankagent.facade.overview.api;

import by.bankagent.facade.overview.Overview;
import by.bankagent.facade.overview.OverviewService;
import by.bankagent.facade.session.SessionPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class OverviewController {

    private final OverviewService overview;

    OverviewController(OverviewService overview) {
        this.overview = overview;
    }

    @GetMapping("/api/v1/overview")
    Overview overview(SessionPrincipal principal) {
        return overview.of(principal.clientId());
    }
}
