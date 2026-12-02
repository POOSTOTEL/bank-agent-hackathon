package by.bankagent.agent.turn;

import by.bankagent.agent.tool.ToolOutcome;
import by.bankagent.agent.trace.RecordedStep;
import by.bankagent.agent.trace.TraceRepository;
import by.bankagent.contracts.agent.StepStatus;
import by.bankagent.contracts.agent.StepType;
import by.bankagent.contracts.agent.TurnStep;
import by.bankagent.contracts.agent.tool.ToolError;
import by.bankagent.contracts.audit.AuditEventType;
import by.bankagent.contracts.audit.ToolCallPayload;
import by.bankagent.contracts.common.SourceRef;
import by.bankagent.contracts.common.Suggestion;
import by.bankagent.contracts.llm.ToolCall;
import by.bankagent.platform.audit.AuditPublisher;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/** Writes the steps of a turn to the trace as they happen; a tool call also goes to the audit journal. */
@Component
class StepRecorder {

    private final TraceRepository trace;
    private final AuditPublisher audit;
    private final TurnMetrics metrics;
    private final Clock clock;

    StepRecorder(TraceRepository trace, AuditPublisher audit, TurnMetrics metrics, Clock clock) {
        this.trace = trace;
        this.audit = audit;
        this.metrics = metrics;
        this.clock = clock;
    }

    TurnStep toolCall(TurnRun run, ToolCall call, ToolOutcome outcome, long durationMs) {
        ToolError error = outcome.result().error();
        TurnStep step = new TurnStep(
                run.nextStepId(), run.nextStepNumber(), StepType.TOOL_CALL, call.name(), call.arguments(),
                summaryOf(outcome), outcome.result().sources(),
                error == null ? StepStatus.SUCCEEDED : StepStatus.FAILED, error, durationMs);
        save(run, new RecordedStep(step, call.id(), outcome.references()));
        audit.publish(AuditEventType.TOOL_CALL, new ToolCallPayload(
                step.stepId(), call.name(), call.arguments(), step.status(), step.summary(), step.sources(),
                error == null ? null : error.code(), durationMs));
        metrics.toolCalled(step);
        return step;
    }

    /** A step the agent makes itself: text normalization or the closing step of the turn. */
    TurnStep ownStep(
            TurnRun run, StepType type, String summary, List<SourceRef> sources, @Nullable ToolError error, long durationMs) {
        TurnStep step = new TurnStep(
                run.nextStepId(), run.nextStepNumber(), type, null, Map.of(), summary, sources,
                error == null ? StepStatus.SUCCEEDED : StepStatus.FAILED, error, durationMs);
        save(run, new RecordedStep(step, null, List.of()));
        return step;
    }

    /**
     * The trace is all an explanation can read later, so an empty result keeps what the tool offered
     * instead, for example that the counterparty is unknown to the bank.
     */
    private static String summaryOf(ToolOutcome outcome) {
        List<Suggestion> suggestions = outcome.result().suggestions();
        if (suggestions.isEmpty()) {
            return outcome.summary();
        }
        return outcome.summary() + ". "
                + suggestions.stream().map(Suggestion::text).collect(Collectors.joining(" "));
    }

    private void save(TurnRun run, RecordedStep step) {
        trace.saveStep(run.turnId(), run.request().chatId(), step, clock.instant());
        run.add(step);
    }
}
