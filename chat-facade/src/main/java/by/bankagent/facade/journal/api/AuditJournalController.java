package by.bankagent.facade.journal.api;

import by.bankagent.contracts.audit.AuditEventPage;
import by.bankagent.contracts.audit.AuditServiceApi;
import by.bankagent.facade.journal.AuditJournal;
import by.bankagent.facade.session.SessionPrincipal;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The audit journal of the client of the session; the journal itself is kept by {@code audit-service}. */
@RestController
class AuditJournalController {

    private static final String DEFAULT_PAGE_SIZE = "50";

    private final AuditJournal journal;

    AuditJournalController(AuditJournal journal) {
        this.journal = journal;
    }

    @GetMapping("/api/v1/audit/events")
    AuditEventPage events(
            SessionPrincipal principal,
            @RequestParam(required = false) @Nullable String chatId,
            @RequestParam(required = false) @Nullable String type,
            @RequestParam(required = false) @Nullable String from,
            @RequestParam(required = false) @Nullable String to,
            @RequestParam(required = false) @Nullable String cursor,
            @RequestParam(defaultValue = DEFAULT_PAGE_SIZE) @Min(1) @Max(AuditServiceApi.MAX_LIMIT) int limit) {
        return journal.events(principal.clientId(), chatId, type, from, to, cursor, limit);
    }
}
