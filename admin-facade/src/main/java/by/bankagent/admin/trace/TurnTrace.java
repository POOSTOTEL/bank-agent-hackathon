package by.bankagent.admin.trace;

import java.util.List;

import by.bankagent.contracts.agent.TurnStep;
import by.bankagent.contracts.audit.AuditEvent;
import org.jspecify.annotations.Nullable;

/**
 * Everything recorded about one turn.
 *
 * @param chatId       taken from the audit events of the turn; null while there are none
 * @param clientId     taken from the audit events of the turn; null while there are none
 * @param calls        model, tool and bank calls of the turn, oldest first
 * @param auditPending true when the audit journal has no call of this turn yet: events reach it asynchronously
 */
public record TurnTrace(
        String turnId,
        @Nullable String chatId,
        @Nullable Long clientId,
        String status,
        List<TurnStep> steps,
        List<AuditEvent> calls,
        boolean auditPending) {
}
