package by.bankagent.agent.turn;

import by.bankagent.agent.text.AgentMessages;
import by.bankagent.agent.trace.TraceRepository;
import by.bankagent.contracts.agent.AnswerFact;
import by.bankagent.contracts.agent.TurnStep;
import by.bankagent.contracts.common.Assumption;
import by.bankagent.contracts.llm.LlmFact;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Keeps unconfirmed statements out of the facts: a fact of the model stays a fact only when it points
 * to a step of this turn or of an earlier turn of the same chat. Anything else becomes an assumption.
 * A fact keeps only the sources of the step it is about ({@link FactSources}).
 */
@Component
class FactVerifier {

    private final TraceRepository trace;
    private final AgentMessages messages;

    FactVerifier(TraceRepository trace, AgentMessages messages) {
        this.trace = trace;
        this.messages = messages;
    }

    VerifiedFacts verify(List<LlmFact> stated, TurnRun run) {
        List<AnswerFact> facts = new ArrayList<>();
        List<Assumption> unbacked = new ArrayList<>();
        for (LlmFact fact : stated) {
            Optional<TurnStep> step = backingStep(fact, run);
            if (step.isPresent()) {
                TurnStep backing = step.get();
                facts.add(new AnswerFact(fact.text(), backing.stepId(), FactSources.of(fact.text(), backing.sources())));
            } else {
                unbacked.add(new Assumption(fact.text(), null, messages.text("answer.fact-without-source")));
            }
        }
        return new VerifiedFacts(facts, unbacked);
    }

    private Optional<TurnStep> backingStep(LlmFact fact, TurnRun run) {
        String reference = fact.stepId();
        if (reference == null || reference.isBlank()) {
            return Optional.empty();
        }
        return run.stepReferredAs(reference).or(() -> trace.findStep(run.request().chatId(), reference));
    }
}
