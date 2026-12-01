package by.bankagent.agent.eval;

import by.bankagent.agent.client.LlmServiceClient;
import by.bankagent.agent.client.RetrievalClient;
import by.bankagent.agent.config.AgentProperties;
import by.bankagent.agent.text.AgentMessages;
import by.bankagent.agent.tool.ToolCatalog;
import by.bankagent.contracts.agent.EvalRunStatus;
import by.bankagent.contracts.agent.EvalScenarioResult;
import by.bankagent.contracts.llm.AgentStepRequest;
import by.bankagent.contracts.llm.AgentStepResponse;
import by.bankagent.contracts.llm.FinalAnswer;
import by.bankagent.contracts.llm.FinalKind;
import by.bankagent.contracts.llm.GlossaryHint;
import by.bankagent.contracts.llm.LlmErrorCode;
import by.bankagent.contracts.llm.LlmMessage;
import by.bankagent.contracts.llm.LlmRole;
import by.bankagent.contracts.llm.ModelProfile;
import by.bankagent.contracts.llm.PendingPaymentContext;
import by.bankagent.contracts.llm.StepContext;
import by.bankagent.contracts.retrieval.NormalizeTextRequest;
import by.bankagent.platform.error.ApiException;
import by.bankagent.platform.error.ErrorMessages;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Component;

/**
 * Executes a model comparison run: the first step of every reference scenario on every requested
 * profile. Tools are never executed and the bank is never called, so the run changes nothing outside
 * its own tables.
 */
@Component
class EvalRunner {

    private static final Logger log = LoggerFactory.getLogger(EvalRunner.class);

    private static final String RUNS_METRIC = "agent.eval.runs";
    private static final String EVAL_INTENT_ID = "eval-pending-intent";
    private static final Duration EVAL_INTENT_LIFETIME = Duration.ofMinutes(5);

    private final EvalRepository repository;
    private final ScenarioCatalog catalog;
    private final ToolCatalog tools;
    private final LlmServiceClient llm;
    private final RetrievalClient retrieval;
    private final TaskExecutor scenarioExecutor;
    private final AgentProperties properties;
    private final AgentMessages messages;
    private final ErrorMessages errorMessages;
    private final MeterRegistry meters;
    private final Clock clock;

    EvalRunner(
            EvalRepository repository,
            ScenarioCatalog catalog,
            ToolCatalog tools,
            LlmServiceClient llm,
            RetrievalClient retrieval,
            @Qualifier(EvalConfiguration.SCENARIO_EXECUTOR) TaskExecutor scenarioExecutor,
            AgentProperties properties,
            AgentMessages messages,
            ErrorMessages errorMessages,
            MeterRegistry meters,
            Clock clock) {
        this.repository = repository;
        this.catalog = catalog;
        this.tools = tools;
        this.llm = llm;
        this.retrieval = retrieval;
        this.scenarioExecutor = scenarioExecutor;
        this.properties = properties;
        this.messages = messages;
        this.errorMessages = errorMessages;
        this.meters = meters;
        this.clock = clock;
    }

    /**
     * Entry point of the background task: whatever happens, the run ends in a final status with a readable reason.
     * The language is passed as a value: the request that started the run is gone, and its locale can no longer be read.
     */
    void run(String runId, List<String> profiles, Locale language) {
        LocaleContextHolder.setLocale(language);
        EvalRunStatus status = EvalRunStatus.FAILED;
        String failureReason = null;
        try {
            repository.markRunning(runId);
            failureReason = evaluate(runId, profiles).orElse(null);
            status = failureReason == null ? EvalRunStatus.COMPLETED : EvalRunStatus.FAILED;
        } catch (ApiException failure) {
            log.warn("Eval run {} stopped with {}", runId, failure.errorCode().code());
            failureReason = errorMessages.detail(failure, messages.locale());
        } catch (Exception failure) {
            log.error("Eval run {} failed unexpectedly", runId, failure);
            failureReason = messages.text("eval.failed.unexpected");
        }
        repository.finish(runId, status, clock.instant(), failureReason);
        meters.counter(RUNS_METRIC, "status", status.name()).increment();
    }

    /** Runs every profile; returns the reason when the run cannot be done as requested. */
    private Optional<String> evaluate(String runId, List<String> profiles) {
        Map<String, ModelProfile> configured = llm.models().items().stream()
                .collect(Collectors.toMap(ModelProfile::id, Function.identity()));
        List<String> unknown = profiles.stream().filter(profile -> !configured.containsKey(profile)).toList();
        if (!unknown.isEmpty()) {
            return Optional.of(messages.text("eval.failed.unknown-profiles", String.join(", ", unknown)));
        }
        LocalDate today = LocalDate.ofInstant(clock.instant(), properties.bankZone());
        MoveMatcher matcher = new MoveMatcher(new ArgumentMatcher(new RelativeDates(today)));
        List<PreparedScenario> prepared = catalog.scenarios().stream().map(scenario -> prepare(scenario, today)).toList();
        for (String profile : profiles) {
            List<CompletableFuture<ScenarioOutcome>> pending = prepared.stream()
                    .map(scenario -> CompletableFuture.supplyAsync(
                            () -> firstStep(scenario, profile, matcher), scenarioExecutor))
                    .toList();
            List<ScenarioOutcome> outcomes = pending.stream().map(CompletableFuture::join).toList();
            repository.saveResult(runId, EvalMetrics.summarize(configured.get(profile), outcomes));
        }
        return Optional.empty();
    }

    private PreparedScenario prepare(ReferenceScenario scenario, LocalDate today) {
        PendingPaymentContext pending = scenario.pendingPayment()
                ? new PendingPaymentContext(EVAL_INTENT_ID, clock.instant().plus(EVAL_INTENT_LIFETIME))
                : null;
        StepContext context = new StepContext(
                today,
                messages.locale().getLanguage(),
                messages.text("client.unnamed", String.valueOf(scenario.clientId())),
                glossaryHints(scenario.utterance()),
                pending);
        List<LlmMessage> conversation = new ArrayList<>(scenario.history());
        conversation.add(new LlmMessage(LlmRole.USER, scenario.utterance(), List.of(), null));
        return new PreparedScenario(scenario, conversation, context);
    }

    /** The same hints a real turn gets; without the glossary the scenario still runs. */
    private List<GlossaryHint> glossaryHints(String utterance) {
        try {
            return retrieval.normalize(new NormalizeTextRequest(utterance)).terms().stream()
                    .map(term -> new GlossaryHint(term.matchedText(), term.canonical()))
                    .distinct()
                    .toList();
        } catch (ApiException failure) {
            log.warn("Glossary lookup failed with {}, the scenario runs without hints", failure.errorCode().code());
            return List.of();
        }
    }

    private ScenarioOutcome firstStep(PreparedScenario prepared, String profile, MoveMatcher matcher) {
        Instant startedAt = clock.instant();
        try {
            AgentStepResponse response = llm.agentStep(
                    new AgentStepRequest(profile, prepared.conversation(), tools.definitions(), prepared.context()));
            if (response.toolCalls().isEmpty() && response.finalAnswer() == null) {
                return failed(prepared.scenario(), LlmErrorCode.LLM_INVALID_OUTPUT.code(), startedAt);
            }
            MoveVerdict verdict = matcher.verdict(prepared.scenario(), response);
            FinalAnswer finalAnswer = response.finalAnswer();
            EvalScenarioResult result = result(
                    prepared.scenario(),
                    finalAnswer == null ? response.toolCalls().getFirst().name() : null,
                    finalAnswer == null ? null : finalAnswer.kind(),
                    verdict, response.usage().latencyMs(), null);
            return new ScenarioOutcome(result, response.usage().promptTokens(), response.usage().completionTokens());
        } catch (ApiException failure) {
            return failed(prepared.scenario(), failure.errorCode().code(), startedAt);
        }
    }

    private ScenarioOutcome failed(ReferenceScenario scenario, String errorCode, Instant startedAt) {
        long elapsedMs = Duration.between(startedAt, clock.instant()).toMillis();
        return new ScenarioOutcome(
                result(scenario, null, null, new MoveVerdict(false, false), elapsedMs, errorCode), 0, 0);
    }

    private static EvalScenarioResult result(
            ReferenceScenario scenario,
            @Nullable String actualTool,
            @Nullable FinalKind actualFinalKind,
            MoveVerdict verdict,
            long latencyMs,
            @Nullable String errorCode) {
        ExpectedMove expected = scenario.acceptedMoves().getFirst();
        return new EvalScenarioResult(
                scenario.id(), scenario.utterance(), expected.tool(), expected.finalKind(), actualTool, actualFinalKind,
                verdict.moveMatched(), verdict.argumentsMatched(), latencyMs, errorCode);
    }

    private record PreparedScenario(ReferenceScenario scenario, List<LlmMessage> conversation, StepContext context) {
    }
}
