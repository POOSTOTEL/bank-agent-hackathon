package by.bankagent.facade.payment;

import static org.assertj.core.api.Assertions.assertThat;

import by.bankagent.contracts.agent.DialogEventType;
import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.contracts.payment.PaymentIntentCloseReason;
import by.bankagent.contracts.payment.PaymentIntentStatus;
import by.bankagent.facade.payment.IntentOutcome.Seen;
import by.bankagent.facade.support.Fixtures;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class IntentOutcomeTest {

    @ParameterizedTest
    @EnumSource(Seen.class)
    void waitingIntentIsNotFinalAndProducesNoEvent(Seen seen) {
        PaymentIntent intent = intent(PaymentIntentStatus.AWAITING_CONFIRMATION, null);

        assertThat(IntentOutcome.isFinal(intent)).isFalse();
        assertThat(IntentOutcome.eventOf(intent, seen)).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(Seen.class)
    void confirmedExpiredAndFailedIntentsProduceTheirEventsWhereverTheyAreSeen(Seen seen) {
        assertThat(IntentOutcome.eventOf(intent(PaymentIntentStatus.CONFIRMED, null), seen))
                .contains(DialogEventType.PAYMENT_CONFIRMED);
        assertThat(IntentOutcome.eventOf(
                intent(PaymentIntentStatus.EXPIRED, PaymentIntentCloseReason.CONFIRMATION_TIMEOUT), seen))
                .contains(DialogEventType.CONFIRMATION_EXPIRED);
        assertThat(IntentOutcome.eventOf(
                intent(PaymentIntentStatus.FAILED, PaymentIntentCloseReason.OTP_ATTEMPTS_EXHAUSTED), seen))
                .contains(DialogEventType.CONFIRMATION_FAILED);
        assertThat(IntentOutcome.eventOf(
                intent(PaymentIntentStatus.FAILED, PaymentIntentCloseReason.BANK_REJECTED), seen))
                .contains(DialogEventType.CONFIRMATION_FAILED);
    }

    @ParameterizedTest
    @EnumSource(Seen.class)
    void replacedIntentProducesSupersededEventWhereverItIsSeen(Seen seen) {
        PaymentIntent intent = intent(PaymentIntentStatus.CANCELLED, PaymentIntentCloseReason.SUPERSEDED);

        assertThat(IntentOutcome.isFinal(intent)).isTrue();
        assertThat(IntentOutcome.eventOf(intent, seen)).contains(DialogEventType.PAYMENT_SUPERSEDED);
    }

    @Test
    void cancellationProducesAnEventOnlyWhenItWasMadeFromTheCard() {
        PaymentIntent intent = intent(PaymentIntentStatus.CANCELLED, PaymentIntentCloseReason.USER_CANCELLED);

        assertThat(IntentOutcome.eventOf(intent, Seen.ON_CARD_CANCEL)).contains(DialogEventType.PAYMENT_CANCELLED);
        assertThat(IntentOutcome.eventOf(intent, Seen.ON_CARD_REQUEST)).isEmpty();
        assertThat(IntentOutcome.eventOf(intent, Seen.BEFORE_TURN)).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value = PaymentIntentStatus.class, names = "AWAITING_CONFIRMATION", mode = EnumSource.Mode.EXCLUDE)
    void everyOtherStatusIsFinal(PaymentIntentStatus status) {
        assertThat(IntentOutcome.isFinal(intent(status, null))).isTrue();
    }

    private static PaymentIntent intent(PaymentIntentStatus status, PaymentIntentCloseReason closeReason) {
        return Fixtures.intent("intent-1", Fixtures.CLIENT_ID, "chat-1", status, closeReason);
    }
}
