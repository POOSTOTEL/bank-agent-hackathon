package by.bankagent.admin.journal.api;

import by.bankagent.admin.journal.AdminJournal;
import by.bankagent.contracts.audit.AuditEventPage;
import by.bankagent.contracts.audit.AuditServiceApi;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The audit journal across all clients; the journal itself is kept by {@code audit-service}. */
@RestController
class AdminJournalController {

    private static final String DEFAULT_PAGE_SIZE = "50";

    private final AdminJournal journal;

    AdminJournalController(AdminJournal journal) {
        this.journal = journal;
    }

    @GetMapping("/api/admin/v1/audit/events")
    AuditEventPage events(
            @RequestParam(required = false) @Nullable Long clientId,
            @RequestParam(required = false) @Nullable String chatId,
            @RequestParam(required = false) @Nullable String turnId,
            @RequestParam(required = false) @Nullable String type,
            @RequestParam(required = false) @Nullable String from,
            @RequestParam(required = false) @Nullable String to,
            @RequestParam(required = false) @Nullable String traceId,
            @RequestParam(required = false) @Nullable String cursor,
            @RequestParam(defaultValue = DEFAULT_PAGE_SIZE) @Min(1) @Max(AuditServiceApi.MAX_LIMIT) int limit) {
        return journal.events(clientId, chatId, turnId, type, from, to, traceId, cursor, limit);
    }
}
