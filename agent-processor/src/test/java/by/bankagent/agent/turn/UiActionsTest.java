package by.bankagent.agent.turn;

import static org.assertj.core.api.Assertions.assertThat;

import by.bankagent.agent.support.TestData;
import by.bankagent.agent.tool.IntentEffect;
import by.bankagent.agent.tool.IntentEffectType;
import by.bankagent.contracts.agent.UiAction;
import by.bankagent.contracts.agent.UiActionType;
import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.contracts.payment.PaymentIntentCloseReason;
import by.bankagent.contracts.payment.PaymentIntentStatus;
import java.util.List;
import org.junit.jupiter.api.Test;

class UiActionsTest {

    private static final String CHAT = "chat-1";

    private final PaymentIntent waiting = TestData.awaitingIntent("intent-1", CHAT);
    private final PaymentIntent cancelled = TestData.intent(
            "intent-1", CHAT, PaymentIntentStatus.CANCELLED, PaymentIntentCloseReason.USER_CANCELLED, null);
    private final PaymentIntent superseded = TestData.intent(
            "intent-1", CHAT, PaymentIntentStatus.CANCELLED, PaymentIntentCloseReason.SUPERSEDED, null);
    private final PaymentIntent expired = TestData.intent(
            "intent-1", CHAT, PaymentIntentStatus.EXPIRED, PaymentIntentCloseReason.CONFIRMATION_TIMEOUT, null);
    private final PaymentIntent replacement = TestData.awaitingIntent("intent-2", CHAT);

    @Test
    void preparedIntentIsShown() {
        assertThat(UiActions.from(List.of(new IntentEffect(IntentEffectType.PREPARED, waiting))))
                .containsExactly(new UiAction(UiActionType.SHOW_PAYMENT_CONFIRMATION, waiting));
    }

    @Test
    void cancellationFromTheChatUpdatesTheCardShownEarlier() {
        assertThat(UiActions.from(List.of(new IntentEffect(IntentEffectType.CANCELLED, cancelled))))
                .containsExactly(new UiAction(UiActionType.UPDATE_PAYMENT_STATUS, cancelled));
    }

    @Test
    void cancellationOfTheIntentShownInTheSameTurnHidesTheCardAndUpdatesIt() {
        assertThat(UiActions.from(List.of(
                new IntentEffect(IntentEffectType.PREPARED, waiting),
                new IntentEffect(IntentEffectType.CANCELLED, cancelled))))
                .containsExactly(new UiAction(UiActionType.UPDATE_PAYMENT_STATUS, cancelled));
    }

    @Test
    void replacementUpdatesTheReplacedCardBeforeShowingTheNewOne() {
        assertThat(UiActions.from(List.of(new IntentEffect(IntentEffectType.PREPARED, replacement, superseded))))
                .containsExactly(
                        new UiAction(UiActionType.UPDATE_PAYMENT_STATUS, superseded),
                        new UiAction(UiActionType.SHOW_PAYMENT_CONFIRMATION, replacement));
    }

    @Test
    void intentFoundExpiredInsteadOfPendingUpdatesItsCard() {
        assertThat(UiActions.from(List.of(new IntentEffect(IntentEffectType.NOTHING_PENDING, expired))))
                .containsExactly(new UiAction(UiActionType.UPDATE_PAYMENT_STATUS, expired));
    }

    @Test
    void nothingPendingWithoutAKnownIntentDoesNothing() {
        assertThat(UiActions.from(List.of(new IntentEffect(IntentEffectType.NOTHING_PENDING, null)))).isEmpty();
    }

    @Test
    void oneIntentIsUpdatedOnceWithItsLatestState() {
        assertThat(UiActions.from(List.of(
                new IntentEffect(IntentEffectType.NOTHING_PENDING, expired),
                new IntentEffect(IntentEffectType.CANCELLED, cancelled))))
                .containsExactly(new UiAction(UiActionType.UPDATE_PAYMENT_STATUS, cancelled));
    }

    @Test
    void otpDialogOpensOnlyForAnIntentAwaitingConfirmation() {
        assertThat(UiActions.from(List.of(new IntentEffect(IntentEffectType.OTP_DIALOG_REQUESTED, waiting))))
                .containsExactly(new UiAction(UiActionType.OPEN_OTP_DIALOG, waiting));
        assertThat(UiActions.from(List.of(new IntentEffect(IntentEffectType.OTP_DIALOG_REQUESTED, expired))))
                .isEmpty();
    }
}
