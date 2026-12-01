package by.bankagent.agent.tool;

import by.bankagent.agent.text.AgentMessages;
import by.bankagent.agent.trace.TraceRepository;
import by.bankagent.contracts.agent.ReasoningTrace;
import by.bankagent.contracts.agent.tool.AgentTool;
import by.bankagent.contracts.agent.tool.GetReasoningTraceParams;
import by.bankagent.contracts.agent.tool.ToolResult;
import by.bankagent.contracts.common.SourceRef;
import by.bankagent.platform.error.ApiException;
import java.util.List;
import org.springframework.stereotype.Component;

/** Answers "why did you decide so?" from the stored trace of the previous turn: no bank call is made. */
@Component
class ReasoningTraceTool implements ToolHandler<GetReasoningTraceParams> {

    private final TraceRepository trace;
    private final AgentMessages messages;

    ReasoningTraceTool(TraceRepository trace, AgentMessages messages) {
        this.trace = trace;
        this.messages = messages;
    }

    @Override
    public AgentTool tool() {
        return AgentTool.GET_REASONING_TRACE;
    }

    @Override
    public ToolOutcome execute(GetReasoningTraceParams parameters, ToolCallContext context) {
        // The turn being executed is not finished yet, so the latest finished one is the turn the user asks about.
        ReasoningTrace previous = trace.latestUserTurn(context.chatId())
                .orElseThrow(() -> new ApiException(ToolFailureCode.NO_PREVIOUS_TURN));
        List<SourceRef> sources = previous.reply().steps().stream()
                .flatMap(step -> step.sources().stream())
                .distinct()
                .toList();
        String summary = messages.text("tool.summary.trace", String.valueOf(previous.reply().steps().size()));
        return ToolOutcome.of(ToolResult.success(previous, sources, List.of()), summary);
    }
}
