package by.bankagent.agent.turn;

import by.bankagent.agent.dialog.DialogState;
import by.bankagent.agent.tool.IntentEffect;
import by.bankagent.agent.trace.FoundReference;
import by.bankagent.agent.trace.RecordedStep;
import by.bankagent.contracts.agent.StepStatus;
import by.bankagent.contracts.agent.StepType;
import by.bankagent.contracts.agent.TurnRequest;
import by.bankagent.contracts.agent.TurnStep;
import by.bankagent.contracts.llm.LlmMessage;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/** Everything one turn accumulates while it runs: its steps, the conversation with the model and what the tools did. */
final class TurnRun {

    private static final String STEP_ID = "%s:%d";

    private final String turnId;
    private final TurnRequest request;
    private final DialogState state;
    private final Instant startedAt;
    private final Instant deadline;
    private final List<RecordedStep> steps = new ArrayList<>();
    private final List<LlmMessage> messages = new ArrayList<>();
    private final Set<String> toolCalls = new HashSet<>();
    private final List<IntentEffect> intentEffects = new ArrayList<>();
    private @Nullable String servedProfile;

    TurnRun(String turnId, TurnRequest request, DialogState state, Instant startedAt, Instant deadline) {
        this.turnId = turnId;
        this.request = request;
        this.state = state;
        this.startedAt = startedAt;
        this.deadline = deadline;
    }

    String turnId() {
        return turnId;
    }

    TurnRequest request() {
        return request;
    }

    /** State of the dialog as it was before this turn. */
    DialogState state() {
        return state;
    }

    Instant startedAt() {
        return startedAt;
    }

    /** Moment the turn must be answered by; every model and tool call is cut at it. */
    Instant deadline() {
        return deadline;
    }

    /** Id the next recorded step will get; a step id is unique within the chat. */
    String nextStepId() {
        return STEP_ID.formatted(turnId, nextStepNumber());
    }

    int nextStepNumber() {
        return steps.size() + 1;
    }

    void add(RecordedStep step) {
        steps.add(step);
    }

    List<TurnStep> steps() {
        return steps.stream().map(RecordedStep::step).toList();
    }

    List<TurnStep> toolSteps(StepStatus status) {
        return steps().stream()
                .filter(step -> step.type() == StepType.TOOL_CALL && step.status() == status)
                .toList();
    }

    /** Finds a step of this turn by the id the model knows it by: the tool call id, else the step id. */
    Optional<TurnStep> stepReferredAs(String reference) {
        return steps.stream()
                .filter(step -> reference.equals(step.toolCallId()) || reference.equals(step.step().stepId()))
                .map(RecordedStep::step)
                .findFirst();
    }

    List<FoundReference> foundReferences() {
        return steps.stream().flatMap(step -> step.references().stream()).toList();
    }

    /** Conversation sent to the model with the next step; tool calls and their results are appended to it. */
    List<LlmMessage> messages() {
        return messages;
    }

    /** Signatures of the tool calls made in this turn, used to refuse a repeated call. */
    Set<String> toolCalls() {
        return toolCalls;
    }

    List<IntentEffect> intentEffects() {
        return intentEffects;
    }

    /** Profile that served the turn: the one {@code llm-service} reported, else the requested one. */
    @Nullable String modelProfile() {
        return servedProfile != null ? servedProfile : request.modelProfile();
    }

    void servedBy(String profile) {
        this.servedProfile = profile;
    }
}
