package by.bankagent.agent.turn;

import by.bankagent.agent.client.RetrievalClient;
import by.bankagent.agent.text.AgentMessages;
import by.bankagent.contracts.agent.StepType;
import by.bankagent.contracts.agent.tool.ToolError;
import by.bankagent.contracts.llm.GlossaryHint;
import by.bankagent.contracts.retrieval.GlossaryMatch;
import by.bankagent.contracts.retrieval.NormalizeTextRequest;
import by.bankagent.platform.error.ApiException;
import by.bankagent.platform.error.ErrorMessages;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * First step of a turn: looks up jargon and abbreviations of the user's text in the glossary. The hints
 * help the model but are not required, so a failed lookup is recorded and the turn goes on without them.
 */
@Component
class TextNormalization {

    private static final Logger log = LoggerFactory.getLogger(TextNormalization.class);

    private final RetrievalClient retrieval;
    private final StepRecorder recorder;
    private final AgentMessages messages;
    private final ErrorMessages errorMessages;
    private final Clock clock;
    private final DeadlineCalls deadlineCalls;

    TextNormalization(
            RetrievalClient retrieval,
            StepRecorder recorder,
            AgentMessages messages,
            ErrorMessages errorMessages,
            Clock clock,
            DeadlineCalls deadlineCalls) {
        this.retrieval = retrieval;
        this.recorder = recorder;
        this.messages = messages;
        this.errorMessages = errorMessages;
        this.clock = clock;
        this.deadlineCalls = deadlineCalls;
    }

    List<GlossaryHint> glossaryHints(TurnRun run) {
        Instant startedAt = clock.instant();
        try {
            NormalizeTextRequest request = new NormalizeTextRequest(run.request().text());
            List<GlossaryMatch> terms = deadlineCalls.before(run.deadline(), () -> retrieval.normalize(request)).terms();
            recorder.ownStep(run, StepType.TEXT_NORMALIZATION, summary(terms), List.of(), null, elapsedMs(startedAt));
            return terms.stream().map(term -> new GlossaryHint(term.matchedText(), term.canonical())).distinct().toList();
        } catch (ApiException failure) {
            log.warn("Glossary lookup failed with {}, the turn continues without hints", failure.errorCode().code());
            ToolError error = new ToolError(
                    failure.errorCode().code(), errorMessages.detail(failure, messages.locale()),
                    failure.errorCode().retryable(), Map.of());
            recorder.ownStep(run, StepType.TEXT_NORMALIZATION, messages.text("step.summary.normalization.failed"),
                    List.of(), error, elapsedMs(startedAt));
            return List.of();
        }
    }

    private String summary(List<GlossaryMatch> terms) {
        if (terms.isEmpty()) {
            return messages.text("step.summary.normalization.none");
        }
        String expansions = terms.stream()
                .map(term -> messages.text("step.summary.normalization.term", term.matchedText(), term.canonical()))
                .collect(Collectors.joining("; "));
        return messages.text("step.summary.normalization.found", expansions);
    }

    private long elapsedMs(Instant startedAt) {
        return Duration.between(startedAt, clock.instant()).toMillis();
    }
}
