package by.bankagent.audit.journal.api;

import java.time.Instant;

import by.bankagent.audit.journal.AuditJournal;
import by.bankagent.audit.journal.EventCursor;
import by.bankagent.audit.journal.EventQuery;
import by.bankagent.contracts.audit.AuditEvent;
import by.bankagent.contracts.audit.AuditEventPage;
import by.bankagent.contracts.audit.AuditEventType;
import by.bankagent.contracts.audit.AuditServiceApi;
import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.platform.error.ApiException;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Read-only by design: the journal has no method that changes or deletes an event. */
@RestController
class EventsController {

    private static final String DEFAULT_LIMIT = "50";

    private final AuditJournal journal;

    EventsController(AuditJournal journal) {
        this.journal = journal;
    }

    @GetMapping(AuditServiceApi.EVENTS)
    AuditEventPage events(
            @RequestParam(name = AuditServiceApi.PARAM_CLIENT_ID, required = false) @Nullable Long clientId,
            @RequestParam(name = AuditServiceApi.PARAM_CHAT_ID, required = false) @Nullable String chatId,
            @RequestParam(name = AuditServiceApi.PARAM_TURN_ID, required = false) @Nullable String turnId,
            @RequestParam(name = AuditServiceApi.PARAM_TYPE, required = false) @Nullable AuditEventType type,
            @RequestParam(name = AuditServiceApi.PARAM_FROM, required = false) @Nullable Instant from,
            @RequestParam(name = AuditServiceApi.PARAM_TO, required = false) @Nullable Instant to,
            @RequestParam(name = AuditServiceApi.PARAM_TRACE_ID, required = false) @Nullable String traceId,
            @RequestParam(name = AuditServiceApi.PARAM_CURSOR, required = false) @Nullable EventCursor cursor,
            @RequestParam(name = AuditServiceApi.PARAM_LIMIT, defaultValue = DEFAULT_LIMIT)
            @Min(1) @Max(AuditServiceApi.MAX_LIMIT) int limit) {
        return journal.page(new EventQuery(clientId, chatId, turnId, type, from, to, traceId, cursor, limit));
    }

    @GetMapping(AuditServiceApi.EVENT)
    AuditEvent event(@PathVariable String eventId) {
        return journal.find(eventId).orElseThrow(() -> new ApiException(CommonErrorCode.NOT_FOUND));
    }
}
