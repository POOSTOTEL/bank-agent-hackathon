package by.bankagent.agent.turn;

import by.bankagent.agent.text.AgentMessages;
import by.bankagent.agent.tool.PaymentIntents;
import by.bankagent.contracts.agent.AgentReply;
import by.bankagent.contracts.agent.AnswerFact;
import by.bankagent.contracts.agent.StepStatus;
import by.bankagent.contracts.agent.StepType;
import by.bankagent.contracts.agent.TurnStatus;
import by.bankagent.contracts.agent.TurnStep;
import by.bankagent.contracts.agent.UiAction;
import by.bankagent.contracts.agent.UiActionType;
import by.bankagent.contracts.agent.tool.ToolError;
import by.bankagent.contracts.audit.AuditEventType;
import by.bankagent.contracts.audit.ErrorPayload;
import by.bankagent.contracts.common.Assumption;
import by.bankagent.contracts.common.DataGap;
import by.bankagent.contracts.common.ErrorCode;
import by.bankagent.contracts.llm.FinalAnswer;
import by.bankagent.contracts.llm.FinalKind;
import by.bankagent.contracts.payment.PaymentIntentCloseReason;
import by.bankagent.platform.audit.AuditPublisher;
import by.bankagent.platform.error.ApiException;
import by.bankagent.platform.error.ErrorMessages;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Turns the end of a turn into the agent's message: the model's final answer after the fact check, or
 * an honest account of what was and was not done when a limit or a failure stopped the turn.
 */
@Component
class ReplyComposer {

    private static final String TURN_OPERATION = "turn";

    private final FactVerifier factVerifier;
    private final StepRecorder recorder;
    private final AgentMessages messages;
    private final ErrorMessages errorMessages;
    private final AuditPublisher audit;

    ReplyComposer(
            FactVerifier factVerifier,
            StepRecorder recorder,
            AgentMessages messages,
            ErrorMessages errorMessages,
            AuditPublisher audit) {
        this.factVerifier = factVerifier;
        this.recorder = recorder;
        this.messages = messages;
        this.errorMessages = errorMessages;
        this.audit = audit;
    }

    AgentReply answered(TurnRun run, FinalAnswer answer, long modelLatencyMs) {
        VerifiedFacts verified = factVerifier.verify(answer.facts(), run);
        List<Assumption> assumptions = new ArrayList<>(answer.assumptions());
        assumptions.addAll(verified.unbacked());
        boolean clarification = answer.kind() == FinalKind.CLARIFICATION;
        if (clarification) {
            // The trace keeps what was asked and why, so that "why did you ask?" can be answered from it.
            String reason = answer.reason() == null ? messages.text("step.summary.clarification.no-reason") : answer.reason();
            recorder.ownStep(run, StepType.CLARIFICATION,
                    messages.text("step.summary.clarification", String.join(", ", answer.missing()), reason),
                    List.of(), null, modelLatencyMs);
        } else {
            recorder.ownStep(run, StepType.FINAL_ANSWER,
                    messages.text("step.summary.answer", String.valueOf(verified.facts().size()),
                            String.valueOf(assumptions.size()), String.valueOf(answer.gaps().size())),
                    List.of(), null, modelLatencyMs);
        }
        List<UiAction> actions = UiActions.from(run.intentEffects());
        return new AgentReply(
                run.turnId(),
                clarification ? TurnStatus.NEEDS_CLARIFICATION : TurnStatus.COMPLETED,
                textFor(withoutUserCodes(answer.text(), run), actions),
                verified.facts(), assumptions, answer.gaps(),
                clarification ? answer.missing() : List.of(),
                clarification ? answer.reason() : null,
                run.steps(), actions, run.modelProfile(), null, run.startedAt());
    }

    /** The answer of a turn that ran out of steps or time: what the tools returned, and that no conclusion was reached. */
    AgentReply incomplete(TurnRun run, TurnLimit limit, Object... limitArguments) {
        String reason = errorMessages.text(limit, messages.locale(), limitArguments);
        recorder.ownStep(run, StepType.FINAL_ANSWER, reason, List.of(),
                new ToolError(limit.code(), reason, limit.retryable(), Map.of()), 0);
        List<UiAction> actions = UiActions.from(run.intentEffects());
        String text = withDraftNotice(messages.text("turn.incomplete", reason, doneSoFar(run), notDone(run)), actions);
        DataGap gap = new DataGap(messages.text("turn.incomplete.gap"), messages.text("turn.incomplete.gap.impact"));
        return new AgentReply(
                run.turnId(), TurnStatus.INCOMPLETE, text, factsOfSucceededSteps(run), List.of(), List.of(gap),
                List.of(), null, run.steps(), actions, run.modelProfile(), null, run.startedAt());
    }

    /** The answer of a turn the model could not finish: the user reads what went wrong and what to do, never a bare code. */
    AgentReply failed(TurnRun run, ApiException failure) {
        ErrorCode code = failure.errorCode();
        Locale locale = messages.locale();
        String detail = errorMessages.detail(failure, locale);
        recorder.ownStep(run, StepType.FINAL_ANSWER, detail, List.of(),
                new ToolError(code.code(), detail, code.retryable(), Map.of()), 0);
        audit.publish(AuditEventType.ERROR,
                new ErrorPayload(code.code(), detail, code.httpStatus(), code.retryable(), TURN_OPERATION));
        List<UiAction> actions = UiActions.from(run.intentEffects());
        // The reply has its own advice, so it names the failure by the agent's text of the code: the remote
        // detail may carry advice of its own and is kept in the step and the audit event as received.
        String reason = errorMessages.text(code, locale);
        String advice = messages.text(code.retryable() ? "turn.failed.retry" : "turn.failed.no-retry");
        String text = withDraftNotice(messages.text("turn.failed", reason, doneSoFar(run), advice), actions);
        return new AgentReply(
                run.turnId(), TurnStatus.FAILED, text, factsOfSucceededSteps(run), List.of(), List.of(),
                List.of(), null, run.steps(), actions, run.modelProfile(), code.code(), run.startedAt());
    }

    /**
     * After a draft is prepared the only wording allowed is the confirmation request: an answer that
     * shows the payment card and does not carry it is replaced, so the text can never read as "sent".
     */
    private String textFor(String modelText, List<UiAction> actions) {
        String confirmationRequest = messages.text("payment.draft-prepared");
        boolean showsCard = showsPaymentCard(actions);
        boolean carriesRequest = modelText.toLowerCase(Locale.ROOT).contains(confirmationRequest.toLowerCase(Locale.ROOT));
        return withReplacementNotice(showsCard && !carriesRequest ? confirmationRequest : modelText, actions);
    }

    private String withoutUserCodes(String modelText, TurnRun run) {
        return OneTimeCodes.hidden(modelText, run.request().text(), messages.text("reply.code-hidden"));
    }

    private String withDraftNotice(String text, List<UiAction> actions) {
        String withDraft = showsPaymentCard(actions) ? text + " " + messages.text("payment.draft-prepared") : text;
        return withReplacementNotice(withDraft, actions);
    }

    /** A draft is never replaced silently: the answer names the draft that stopped being valid. */
    private String withReplacementNotice(String text, List<UiAction> actions) {
        StringBuilder result = new StringBuilder(text);
        actions.stream()
                .filter(action -> action.type() == UiActionType.UPDATE_PAYMENT_STATUS)
                .map(UiAction::paymentIntent)
                .filter(intent -> intent.closeReason() == PaymentIntentCloseReason.SUPERSEDED)
                .map(intent -> messages.text("payment.draft-replaced", PaymentIntents.summaryArguments(intent)))
                .filter(notice -> !text.contains(notice))
                .forEach(notice -> result.append(' ').append(notice));
        return result.toString();
    }

    private static boolean showsPaymentCard(List<UiAction> actions) {
        return actions.stream().anyMatch(action -> action.type() == UiActionType.SHOW_PAYMENT_CONFIRMATION);
    }

    private String doneSoFar(TurnRun run) {
        List<TurnStep> succeeded = run.toolSteps(StepStatus.SUCCEEDED);
        return succeeded.isEmpty()
                ? messages.text("turn.done.nothing")
                : messages.text("turn.done", summaries(succeeded));
    }

    private String notDone(TurnRun run) {
        List<TurnStep> failed = run.toolSteps(StepStatus.FAILED);
        return failed.isEmpty()
                ? messages.text("turn.not-done.conclusion")
                : messages.text("turn.not-done.steps", summaries(failed));
    }

    /** A model stuck in a loop repeats the same step; its outcome is told once. */
    private static String summaries(List<TurnStep> steps) {
        return steps.stream().map(TurnStep::summary).distinct().collect(Collectors.joining("; "));
    }

    private static List<AnswerFact> factsOfSucceededSteps(TurnRun run) {
        return run.toolSteps(StepStatus.SUCCEEDED).stream()
                .filter(step -> step.summary() != null)
                .map(step -> new AnswerFact(step.summary(), step.stepId(), step.sources()))
                .toList();
    }
}
