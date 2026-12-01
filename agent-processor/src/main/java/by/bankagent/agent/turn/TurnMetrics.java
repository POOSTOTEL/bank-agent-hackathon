package by.bankagent.agent.turn;

import static by.bankagent.agent.tool.ToolFailureCode.UNKNOWN_TOOL;

import by.bankagent.contracts.agent.AgentReply;
import by.bankagent.contracts.agent.StepStatus;
import by.bankagent.contracts.agent.TurnStep;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import org.springframework.stereotype.Component;

/** Metrics of the agent's own work: turns and tool calls. The model metrics are written by {@code LlmGateway}. */
@Component
class TurnMetrics {

    private static final String TURN_DURATION = "agent.turn.duration";
    private static final String TURN_STEPS = "agent.turn.steps";
    private static final String TOOL_DURATION = "agent.tool.duration";
    private static final String TOOL_ERRORS = "agent.tool.errors";

    private static final String UNKNOWN_TOOL_TAG = "unknown";

    private final MeterRegistry meters;

    TurnMetrics(MeterRegistry meters) {
        this.meters = meters;
    }

    void turnFinished(AgentReply reply, Duration duration) {
        meters.timer(TURN_DURATION, "status", reply.status().name()).record(duration);
        DistributionSummary.builder(TURN_STEPS).register(meters).record(reply.steps().size());
    }

    /** The name of an unknown tool comes from the model and could be anything, so it is not used as a tag value. */
    void toolCalled(TurnStep step) {
        boolean unknownTool = step.error() != null && UNKNOWN_TOOL.code().equals(step.error().code());
        String tool = step.tool() == null || unknownTool ? UNKNOWN_TOOL_TAG : step.tool();
        meters.timer(TOOL_DURATION, "tool", tool, "status", step.status().name())
                .record(Duration.ofMillis(step.durationMs()));
        if (step.status() == StepStatus.FAILED && step.error() != null) {
            meters.counter(TOOL_ERRORS, "tool", tool, "code", step.error().code()).increment();
        }
    }
}
