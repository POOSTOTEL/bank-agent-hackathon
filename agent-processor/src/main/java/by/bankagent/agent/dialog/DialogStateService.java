package by.bankagent.agent.dialog;

import by.bankagent.agent.trace.FoundReference;
import by.bankagent.agent.trace.RecordedStep;
import by.bankagent.agent.trace.TraceRepository;
import by.bankagent.contracts.agent.AgentReply;
import by.bankagent.contracts.agent.ReasoningTrace;
import by.bankagent.contracts.agent.TurnStatus;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

/** Gives a turn the state of its dialog: from Redis, or rebuilt from the trace when Redis has lost it. */
@Service
public class DialogStateService {

    private final DialogStateStore store;
    private final TraceRepository trace;

    DialogStateService(DialogStateStore store, TraceRepository trace) {
        this.store = store;
        this.trace = trace;
    }

    public DialogState load(String chatId) {
        return store.find(chatId).orElseGet(() -> restore(chatId));
    }

    public void save(String chatId, DialogState state) {
        store.save(chatId, state);
    }

    private DialogState restore(String chatId) {
        List<FoundReference> references = trace.latestStepsWithReferences(chatId, DialogState.MAX_REFERENCES).stream()
                .map(RecordedStep::references)
                .flatMap(List::stream)
                .toList();
        return DialogState.empty()
                .withFound(references)
                .withActiveIntent(ActiveIntent.latestIn(references).orElse(null))
                .withClarification(trace.latestUserTurn(chatId)
                        .map(ReasoningTrace::reply)
                        .map(DialogStateService::clarificationOf)
                        .orElse(null));
    }

    /** The question of an answer that asked one, so that the next turn knows what the user is replying to. */
    public static @Nullable PendingClarification clarificationOf(AgentReply reply) {
        return reply.status() == TurnStatus.NEEDS_CLARIFICATION
                ? new PendingClarification(reply.missing(), reply.clarificationReason())
                : null;
    }
}
