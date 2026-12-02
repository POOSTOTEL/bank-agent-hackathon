package by.bankagent.agent.turn;

import by.bankagent.agent.tool.IntentEffect;
import by.bankagent.contracts.agent.UiAction;
import by.bankagent.contracts.agent.UiActionType;
import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.contracts.payment.PaymentIntentStatus;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Derives what the UI has to do from what the tools did in the turn. The model's text plays no part:
 * the payment card appears only for an intent {@code prepare_payment} created, the OTP dialog only
 * after {@code request_otp_dialog} found the pending intent, and a status update only for an intent
 * the turn cancelled, replaced or found expired.
 */
final class UiActions {

    private UiActions() {
    }

    /** Status updates come first, so that a replaced card is closed before its replacement is shown. */
    static List<UiAction> from(List<IntentEffect> effectsInOrder) {
        PaymentIntent toShow = null;
        PaymentIntent toConfirm = null;
        Map<String, PaymentIntent> toUpdate = new LinkedHashMap<>();
        for (IntentEffect effect : effectsInOrder) {
            switch (effect.type()) {
                case PREPARED -> {
                    toShow = awaiting(effect.intent());
                    update(toUpdate, effect.replaced());
                    // A repeated request of the turn may get its intent back already closed.
                    update(toUpdate, effect.intent());
                }
                case OTP_DIALOG_REQUESTED -> toConfirm = awaiting(effect.intent());
                case CANCELLED, NOTHING_PENDING -> {
                    toShow = null;
                    toConfirm = null;
                    update(toUpdate, effect.intent());
                }
                case PENDING_FOUND -> {
                }
            }
        }
        List<UiAction> actions = new ArrayList<>();
        toUpdate.values().forEach(intent -> actions.add(new UiAction(UiActionType.UPDATE_PAYMENT_STATUS, intent)));
        if (toShow != null) {
            actions.add(new UiAction(UiActionType.SHOW_PAYMENT_CONFIRMATION, toShow));
        }
        if (toConfirm != null) {
            actions.add(new UiAction(UiActionType.OPEN_OTP_DIALOG, toConfirm));
        }
        return List.copyOf(actions);
    }

    /** Keeps the latest state of each closed intent; an intent still awaiting confirmation needs no update. */
    private static void update(Map<String, PaymentIntent> toUpdate, @Nullable PaymentIntent intent) {
        if (intent != null && intent.status() != PaymentIntentStatus.AWAITING_CONFIRMATION) {
            toUpdate.remove(intent.intentId());
            toUpdate.put(intent.intentId(), intent);
        }
    }

    private static @Nullable PaymentIntent awaiting(@Nullable PaymentIntent intent) {
        return intent != null && intent.status() == PaymentIntentStatus.AWAITING_CONFIRMATION ? intent : null;
    }
}
