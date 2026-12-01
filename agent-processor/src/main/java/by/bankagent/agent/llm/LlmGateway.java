package by.bankagent.agent.llm;

import by.bankagent.agent.client.LlmServiceClient;
import by.bankagent.agent.trace.LlmCallRecord;
import by.bankagent.agent.trace.TraceRepository;
import by.bankagent.contracts.audit.AuditEventType;
import by.bankagent.contracts.audit.LlmCallOutcome;
import by.bankagent.contracts.audit.LlmCallPayload;
import by.bankagent.contracts.llm.AgentStepRequest;
import by.bankagent.contracts.llm.AgentStepResponse;
import by.bankagent.contracts.llm.FinalAnswer;
import by.bankagent.contracts.llm.FinalKind;
import by.bankagent.contracts.llm.LlmErrorCode;
import by.bankagent.contracts.llm.LlmUsage;
import by.bankagent.contracts.llm.ToolCall;
import by.bankagent.platform.audit.AuditPublisher;
import by.bankagent.platform.error.ApiException;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * Asks {@code llm-service} for the next step of a turn and leaves a record of every call: the full
 * request and response in {@code llm_call}, an {@code LLM_CALL} audit event and the model metrics.
 */
@Component
public class LlmGateway {

    /** Shown as the profile of a call that failed before {@code llm-service} named the profile it chose. */
    private static final String DEFAULT_PROFILE = "default";
    private static final String UNKNOWN_MODEL = "unknown";

    private static final String LATENCY_METRIC = "agent.llm.latency";
    private static final String TOKENS_METRIC = "agent.llm.tokens";

    private final LlmServiceClient llm;
    private final TraceRepository trace;
    private final AuditPublisher audit;
    private final MeterRegistry meters;
    private final Clock clock;

    LlmGateway(LlmServiceClient llm, TraceRepository trace, AuditPublisher audit, MeterRegistry meters, Clock clock) {
        this.llm = llm;
        this.trace = trace;
        this.audit = audit;
        this.meters = meters;
        this.clock = clock;
    }

    /**
     * @param stepNumber number of the model step within the turn, from 1
     * @throws ApiException when the model is unavailable or its answer is neither tool calls nor a final message
     */
    public AgentStepResponse nextStep(AgentStepRequest request, String turnId, String chatId, int stepNumber) {
        Instant startedAt = clock.instant();
        AgentStepResponse response;
        try {
            response = llm.agentStep(request);
        } catch (ApiException failure) {
            record(request, null, failure.errorCode().code(), turnId, chatId, stepNumber, startedAt);
            throw failure;
        }
        if (response.toolCalls().isEmpty() == (response.finalAnswer() == null)) {
            record(request, response, LlmErrorCode.LLM_INVALID_OUTPUT.code(), turnId, chatId, stepNumber, startedAt);
            throw new ApiException(LlmErrorCode.LLM_INVALID_OUTPUT);
        }
        record(request, response, null, turnId, chatId, stepNumber, startedAt);
        return response;
    }

    private void record(
            AgentStepRequest request,
            @Nullable AgentStepResponse response,
            @Nullable String errorCode,
            String turnId,
            String chatId,
            int stepNumber,
            Instant startedAt) {
        Instant finishedAt = clock.instant();
        LlmUsage usage = response == null ? null : response.usage();
        String profile = usage != null ? usage.profile() : request.profile() != null ? request.profile() : DEFAULT_PROFILE;
        String model = usage == null ? null : usage.model();
        String promptVersion = usage == null ? null : usage.promptVersion();
        int promptTokens = usage == null ? 0 : usage.promptTokens();
        int completionTokens = usage == null ? 0 : usage.completionTokens();
        long latencyMs = usage == null ? Duration.between(startedAt, finishedAt).toMillis() : usage.latencyMs();
        LlmCallOutcome outcome = errorCode == null ? outcome(response) : LlmCallOutcome.ERROR;

        trace.saveLlmCall(new LlmCallRecord(
                turnId, chatId, stepNumber, profile, model, promptVersion, request, response, promptTokens,
                completionTokens, latencyMs, outcome, errorCode, finishedAt));
        audit.publish(AuditEventType.LLM_CALL, new LlmCallPayload(
                profile, model, promptVersion, promptTokens, completionTokens, latencyMs, outcome,
                requestedTools(response), errorCode));

        String modelTag = model == null ? UNKNOWN_MODEL : model;
        meters.timer(LATENCY_METRIC, "profile", profile, "model", modelTag, "outcome", outcome.name())
                .record(Duration.ofMillis(latencyMs));
        meters.counter(TOKENS_METRIC, "profile", profile, "model", modelTag, "kind", "prompt").increment(promptTokens);
        meters.counter(TOKENS_METRIC, "profile", profile, "model", modelTag, "kind", "completion")
                .increment(completionTokens);
    }

    private static LlmCallOutcome outcome(@Nullable AgentStepResponse response) {
        FinalAnswer finalAnswer = response == null ? null : response.finalAnswer();
        if (finalAnswer == null) {
            return LlmCallOutcome.TOOL_CALLS;
        }
        return finalAnswer.kind() == FinalKind.CLARIFICATION ? LlmCallOutcome.CLARIFICATION : LlmCallOutcome.FINAL_ANSWER;
    }

    private static List<String> requestedTools(@Nullable AgentStepResponse response) {
        return response == null ? List.of() : response.toolCalls().stream().map(ToolCall::name).toList();
    }
}
