package by.bankagent.agent.turn;

import by.bankagent.agent.config.AgentProperties;
import by.bankagent.agent.dialog.DialogState;
import by.bankagent.agent.dialog.DialogStateService;
import by.bankagent.agent.llm.LlmGateway;
import by.bankagent.agent.text.AgentMessages;
import by.bankagent.agent.tool.IntentEffect;
import by.bankagent.agent.tool.ToolCallContext;
import by.bankagent.agent.tool.ToolCatalog;
import by.bankagent.agent.tool.ToolExecutor;
import by.bankagent.agent.tool.ToolOutcome;
import by.bankagent.agent.trace.TraceRepository;
import by.bankagent.agent.trace.TurnKind;
import by.bankagent.agent.trace.TurnStart;
import by.bankagent.contracts.agent.AgentErrorCode;
import by.bankagent.contracts.agent.AgentReply;
import by.bankagent.contracts.agent.ConversationMessage;
import by.bankagent.contracts.agent.ConversationRole;
import by.bankagent.contracts.agent.TurnRequest;
import by.bankagent.contracts.agent.tool.ToolError;
import by.bankagent.contracts.agent.tool.ToolResult;
import by.bankagent.contracts.llm.AgentStepRequest;
import by.bankagent.contracts.llm.AgentStepResponse;
import by.bankagent.contracts.llm.PendingPaymentContext;
import by.bankagent.contracts.llm.StepContext;
import by.bankagent.contracts.llm.ToolCall;
import by.bankagent.platform.context.CallContext;
import by.bankagent.platform.error.ApiException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Runs a turn: the model proposes the next step, this service executes the requested tools and gives
 * the results back, until the model answers or a limit is reached. Every step is written to the trace
 * as it happens. No step signs a payment: the tools can only prepare or cancel an intent.
 */
@Service
public class TurnService {

    private final AgentProperties properties;
    private final Clock clock;
    private final TraceRepository trace;
    private final DialogStateService states;
    private final ClientNames clientNames;
    private final TextNormalization normalization;
    private final Conversation conversation;
    private final ToolCatalog catalog;
    private final ToolExecutor tools;
    private final LlmGateway llm;
    private final StepRecorder recorder;
    private final ReplyComposer replies;
    private final TurnMetrics metrics;
    private final AgentMessages messages;
    private final DeadlineCalls deadlineCalls;

    TurnService(
            AgentProperties properties,
            Clock clock,
            TraceRepository trace,
            DialogStateService states,
            ClientNames clientNames,
            TextNormalization normalization,
            Conversation conversation,
            ToolCatalog catalog,
            ToolExecutor tools,
            LlmGateway llm,
            StepRecorder recorder,
            ReplyComposer replies,
            TurnMetrics metrics,
            AgentMessages messages,
            DeadlineCalls deadlineCalls) {
        this.properties = properties;
        this.clock = clock;
        this.trace = trace;
        this.states = states;
        this.clientNames = clientNames;
        this.normalization = normalization;
        this.conversation = conversation;
        this.catalog = catalog;
        this.tools = tools;
        this.llm = llm;
        this.recorder = recorder;
        this.replies = replies;
        this.metrics = metrics;
        this.messages = messages;
        this.deadlineCalls = deadlineCalls;
    }

    public AgentReply process(TurnRequest request) {
        String turnId = UUID.randomUUID().toString();
        bindCallContext(request, turnId);
        Instant startedAt = clock.instant();
        trace.startTurn(new TurnStart(
                turnId, request.chatId(), request.clientId(), TurnKind.USER_MESSAGE, request.text(),
                request.modelProfile(), startedAt));
        DialogState state = clientNames.named(states.load(request.chatId()), request.clientId());
        TurnRun run = new TurnRun(turnId, request, state, startedAt, startedAt.plus(properties.turnTimeout()));

        AgentReply reply = answer(run);

        Instant finishedAt = clock.instant();
        trace.finishTurn(reply, finishedAt);
        states.save(request.chatId(), stateAfter(run, reply));
        metrics.turnFinished(reply, Duration.between(startedAt, finishedAt));
        return reply;
    }

    public AgentReply finishedTurn(String turnId) {
        return trace.findReply(turnId).orElseThrow(() -> new ApiException(AgentErrorCode.TURN_NOT_FOUND));
    }

    /** A failure of the model ends the turn with a readable answer; failures of tools never reach this point. */
    private AgentReply answer(TurnRun run) {
        try {
            return runLoop(run);
        } catch (ApiException failure) {
            return replies.failed(run, failure);
        } catch (DeadlineCalls.TurnTimedOut timedOut) {
            return replies.incomplete(
                    run, TurnLimit.TIME_LIMIT_REACHED, String.valueOf(properties.turnTimeout().toSeconds()));
        }
    }

    private AgentReply runLoop(TurnRun run) {
        StepContext context = stepContext(run);
        run.messages().addAll(conversation.opening(run.request(), run.state()));
        for (int modelStep = 1; modelStep <= properties.maxSteps(); modelStep++) {
            AgentStepRequest stepRequest =
                    new AgentStepRequest(run.request().modelProfile(), run.messages(), catalog.definitions(), context);
            int stepNumber = modelStep;
            AgentStepResponse response = deadlineCalls.before(run.deadline(),
                    () -> llm.nextStep(stepRequest, run.turnId(), run.request().chatId(), stepNumber));
            run.servedBy(response.usage().profile());
            if (response.finalAnswer() != null) {
                return replies.answered(run, response.finalAnswer(), response.usage().latencyMs());
            }
            run.messages().add(conversation.toolCalls(response.toolCalls()));
            for (ToolCall call : response.toolCalls()) {
                callTool(run, call);
            }
        }
        return replies.incomplete(run, TurnLimit.STEP_LIMIT_REACHED, String.valueOf(properties.maxSteps()));
    }

    private void callTool(TurnRun run, ToolCall call) {
        Instant startedAt = clock.instant();
        ToolCallContext context = new ToolCallContext(
                run.request().clientId(), run.request().chatId(), run.turnId(), run.nextStepId(),
                userTexts(run.request()));
        ToolOutcome outcome;
        try {
            outcome = deadlineCalls.before(run.deadline(), () -> tools.execute(call, context, run.toolCalls()));
        } catch (DeadlineCalls.TurnTimedOut timedOut) {
            recorder.toolCall(run, call, unfinished(), Duration.between(startedAt, clock.instant()).toMillis());
            throw timedOut;
        }
        recorder.toolCall(run, call, outcome, Duration.between(startedAt, clock.instant()).toMillis());
        if (outcome.intentEffect() != null) {
            run.intentEffects().add(outcome.intentEffect());
        }
        run.messages().add(conversation.toolResult(call, outcome.result()));
    }

    private static List<String> userTexts(TurnRequest request) {
        List<String> texts = new ArrayList<>();
        for (ConversationMessage message : request.history()) {
            if (message.role() == ConversationRole.USER) {
                texts.add(message.text());
            }
        }
        texts.add(request.text());
        return texts;
    }

    /** A tool call cut at the deadline: whatever it did on the other side is unknown to the turn. */
    private ToolOutcome unfinished() {
        String summary = messages.text("step.summary.tool.timed-out");
        TurnLimit limit = TurnLimit.TIME_LIMIT_REACHED;
        ToolError error = new ToolError(limit.code(), summary, limit.retryable(), Map.of());
        return new ToolOutcome(ToolResult.failure(error), summary, List.of(), null);
    }

    private StepContext stepContext(TurnRun run) {
        Instant now = clock.instant();
        PendingPaymentContext pending = run.state().pendingIntentAt(now)
                .map(intent -> new PendingPaymentContext(intent.intentId(), intent.expiresAt()))
                .orElse(null);
        return new StepContext(
                LocalDate.ofInstant(now, properties.bankZone()),
                messages.locale().getLanguage(),
                clientNames.nameFor(run.state(), run.request().clientId()),
                normalization.glossaryHints(run),
                pending);
    }

    private static DialogState stateAfter(TurnRun run, AgentReply reply) {
        DialogState state = run.state()
                .withFound(run.foundReferences())
                .withClarification(DialogStateService.clarificationOf(reply));
        for (IntentEffect effect : run.intentEffects()) {
            state = state.withIntentEffect(effect);
        }
        return state;
    }

    /** The turn id is created here; the client is bound only when the caller named the bank user. */
    private static void bindCallContext(TurnRequest request, String turnId) {
        CallContext.bindChat(request.chatId());
        CallContext.bindTurn(turnId);
        CallContext.userId().ifPresent(userId -> CallContext.bindClient(request.clientId(), userId));
    }
}
