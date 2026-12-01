package by.bankagent.agent.turn;

import by.bankagent.agent.tool.IntentEffect;
import by.bankagent.contracts.agent.UiAction;
import by.bankagent.contracts.agent.UiActionType;
import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.contracts.payment.PaymentIntentStatus;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Derives what the UI has to do from what the tools did in the turn. The model's text plays no part:
 * the payment card appears only for an intent {@code prepare_payment} created, the OTP dialog only
 * after {@code request_otp_dialog} found the pending intent.
 */
final class UiActions {

    private UiActions() {
    }

    static List<UiAction> from(List<IntentEffect> effectsInOrder) {
        PaymentIntent toShow = null;
        PaymentIntent toConfirm = null;
        for (IntentEffect effect : effectsInOrder) {
            switch (effect.type()) {
                case PREPARED -> toShow = awaiting(effect.intent());
                case OTP_DIALOG_REQUESTED -> toConfirm = awaiting(effect.intent());
                case CANCELLED, NOTHING_PENDING -> {
                    toShow = null;
                    toConfirm = null;
                }
                case PENDING_FOUND -> {
                }
            }
        }
        List<UiAction> actions = new ArrayList<>();
        if (toShow != null) {
            actions.add(new UiAction(UiActionType.SHOW_PAYMENT_CONFIRMATION, toShow));
        }
        if (toConfirm != null) {
            actions.add(new UiAction(UiActionType.OPEN_OTP_DIALOG, toConfirm));
        }
        return List.copyOf(actions);
    }

    private static @Nullable PaymentIntent awaiting(@Nullable PaymentIntent intent) {
        return intent != null && intent.status() == PaymentIntentStatus.AWAITING_CONFIRMATION ? intent : null;
    }
}
