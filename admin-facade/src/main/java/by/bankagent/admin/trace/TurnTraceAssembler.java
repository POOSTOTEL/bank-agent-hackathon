package by.bankagent.admin.trace;

import java.util.Comparator;
import java.util.List;
import java.util.Set;

import by.bankagent.admin.AdminErrorCode;
import by.bankagent.admin.journal.AuditServiceClient;
import by.bankagent.contracts.agent.AgentErrorCode;
import by.bankagent.contracts.agent.AgentReply;
import by.bankagent.contracts.audit.AuditEvent;
import by.bankagent.contracts.audit.AuditEventType;
import by.bankagent.contracts.audit.AuditServiceApi;
import by.bankagent.platform.error.ApiException;
import org.springframework.stereotype.Service;

/** Joins the steps of a turn kept by {@code agent-processor} with the call events of the audit journal. */
@Service
public class TurnTraceAssembler {

    private static final Set<AuditEventType> CALL_TYPES =
            Set.of(AuditEventType.LLM_CALL, AuditEventType.TOOL_CALL, AuditEventType.BANK_API_CALL);

    private final AgentTurnClient agent;
    private final AuditServiceClient auditService;

    public TurnTraceAssembler(AgentTurnClient agent, AuditServiceClient auditService) {
        this.agent = agent;
        this.auditService = auditService;
    }

    public TurnTrace trace(String turnId) {
        AgentReply turn = finishedTurn(turnId);
        List<AuditEvent> turnEvents = auditService
                .events(null, null, turnId, null, null, null, null, null, AuditServiceApi.MAX_LIMIT)
                .items();
        List<AuditEvent> calls = turnEvents.stream()
                .filter(event -> CALL_TYPES.contains(event.type()))
                .sorted(Comparator.comparing(AuditEvent::occurredAt))
                .toList();
        AuditEvent anyEvent = turnEvents.isEmpty() ? null : turnEvents.getFirst();
        return new TurnTrace(
                turn.turnId(),
                anyEvent == null ? null : anyEvent.chatId(),
                anyEvent == null ? null : anyEvent.clientId(),
                turn.status().name(),
                turn.steps(),
                calls,
                calls.isEmpty());
    }

    /** The turn is unknown to the administrator under the code of the admin facade, not of the agent. */
    private AgentReply finishedTurn(String turnId) {
        try {
            return agent.turn(turnId);
        } catch (ApiException failure) {
            if (failure.hasCode(AgentErrorCode.TURN_NOT_FOUND)) {
                throw new ApiException(AdminErrorCode.TURN_NOT_FOUND, failure);
            }
            throw failure;
        }
    }
}
