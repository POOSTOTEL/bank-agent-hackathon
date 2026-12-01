package by.bankagent.agent.dialog;

import by.bankagent.agent.tool.IntentEffect;
import by.bankagent.agent.trace.FoundReference;
import by.bankagent.contracts.payment.PaymentIntent;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Working state of a dialog between turns. It is a cache of what the trace already holds: when it is
 * lost, {@link DialogStateService} rebuilds it.
 *
 * @param clientName           name of the client, kept to describe the dialog to the model without a bank call
 * @param pendingClarification the question the last answer asked; null when nothing is awaited
 * @param references           objects found in earlier turns, oldest first
 * @param activeIntent         intent awaiting confirmation; null when there is none
 */
public record DialogState(
        @Nullable String clientName,
        @Nullable PendingClarification pendingClarification,
        List<FoundReference> references,
        @Nullable ActiveIntent activeIntent) {

    /** References kept for later turns; older ones stay in the trace only. */
    static final int MAX_REFERENCES = 20;

    public DialogState {
        references = List.copyOf(references);
    }

    static DialogState empty() {
        return new DialogState(null, null, List.of(), null);
    }

    public DialogState withClientName(String name) {
        return new DialogState(name, pendingClarification, references, activeIntent);
    }

    public DialogState withClarification(@Nullable PendingClarification clarification) {
        return new DialogState(clientName, clarification, references, activeIntent);
    }

    public DialogState withFound(List<FoundReference> found) {
        List<FoundReference> all = new ArrayList<>(references);
        all.addAll(found);
        List<FoundReference> kept = all.subList(Math.max(0, all.size() - MAX_REFERENCES), all.size());
        return new DialogState(clientName, pendingClarification, kept, activeIntent);
    }

    /** Applies what a tool call did to the intent of the chat. */
    public DialogState withIntentEffect(IntentEffect effect) {
        return switch (effect.type()) {
            case PREPARED, PENDING_FOUND, OTP_DIALOG_REQUESTED -> withActiveIntent(
                    Optional.ofNullable(effect.intent()).flatMap(ActiveIntent::of).orElse(null));
            case NOTHING_PENDING, CANCELLED -> withActiveIntent(null);
        };
    }

    /** Applies a change of an intent reported from outside a turn: only the active intent can be closed by it. */
    public DialogState withIntentChanged(PaymentIntent intent) {
        Optional<ActiveIntent> changed = ActiveIntent.of(intent);
        if (changed.isPresent()) {
            return withActiveIntent(changed.get());
        }
        boolean closesActive = activeIntent != null && activeIntent.intentId().equals(intent.intentId());
        return closesActive ? withActiveIntent(null) : this;
    }

    /** The intent that still awaits confirmation at the given moment. */
    public Optional<ActiveIntent> pendingIntentAt(Instant moment) {
        return Optional.ofNullable(activeIntent).filter(intent -> intent.awaitsAt(moment));
    }

    DialogState withActiveIntent(@Nullable ActiveIntent intent) {
        return new DialogState(clientName, pendingClarification, references, intent);
    }
}
