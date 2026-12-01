package by.bankagent.facade.journal;

import java.time.Instant;

import by.bankagent.contracts.audit.AuditEventPage;
import by.bankagent.contracts.audit.AuditEventType;
import by.bankagent.contracts.audit.AuditServiceApi;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

/** Reading of the audit journal kept by {@code audit-service}. */
@HttpExchange
public interface AuditServiceClient {

    @GetExchange(AuditServiceApi.EVENTS)
    AuditEventPage events(
            @RequestParam(AuditServiceApi.PARAM_CLIENT_ID) long clientId,
            @RequestParam(name = AuditServiceApi.PARAM_CHAT_ID, required = false) @Nullable String chatId,
            @RequestParam(name = AuditServiceApi.PARAM_TYPE, required = false) @Nullable AuditEventType type,
            @RequestParam(name = AuditServiceApi.PARAM_FROM, required = false) @Nullable Instant from,
            @RequestParam(name = AuditServiceApi.PARAM_TO, required = false) @Nullable Instant to,
            @RequestParam(name = AuditServiceApi.PARAM_CURSOR, required = false) @Nullable String cursor,
            @RequestParam(AuditServiceApi.PARAM_LIMIT) int limit);
}
