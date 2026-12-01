package by.bankagent.payment.intent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Stream;

import by.bankagent.contracts.bankadapter.PaymentRecipient;
import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.payment.PaymentErrorCode;
import by.bankagent.contracts.payment.PaymentIntentCloseReason;
import by.bankagent.contracts.payment.PaymentIntentStatus;
import by.bankagent.contracts.payment.PaymentRequisites;
import by.bankagent.platform.error.ApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class IntentTest {

    private static final Instant CREATED = Instant.parse("2026-12-01T10:00:00Z");
    private static final Duration TIME_TO_LIVE = Duration.ofMinutes(5);
    private static final Instant DEADLINE = CREATED.plus(TIME_TO_LIVE);
    private static final Instant LATER = CREATED.plusSeconds(60);
    private static final int OTP_ATTEMPTS = 3;

    @Test
    void newIntentAwaitsConfirmationUntilItsDeadline() {
        Intent intent = awaiting();

        assertThat(intent.status()).isEqualTo(PaymentIntentStatus.AWAITING_CONFIRMATION);
        assertThat(intent.closeReason()).isNull();
        assertThat(intent.closedAt()).isNull();
        assertThat(intent.createdAt()).isEqualTo(CREATED);
        assertThat(intent.expiresAt()).isEqualTo(DEADLINE);
        assertThat(intent.otpAttemptsLeft()).isEqualTo(OTP_ATTEMPTS);
        assertThat(intent.requisitesHash()).isEqualTo(RequisitesHash.of(intent.requisites()));
        assertThat(intent.documentId()).isEqualTo(20095400L);
        assertThat(intent.documentStatus()).isEqualTo(PaymentStatus.READY_TO_SIGN);
        assertThat(intent.bankReference()).isNull();
    }

    @Test
    void confirmationStoresTheBankAnswer() {
        Intent confirmed = awaiting().confirm(PaymentStatus.ACCEPTED, "IFT0000020095400", LATER);

        assertThat(confirmed.status()).isEqualTo(PaymentIntentStatus.CONFIRMED);
        assertThat(confirmed.closeReason()).isNull();
        assertThat(confirmed.documentStatus()).isEqualTo(PaymentStatus.ACCEPTED);
        assertThat(confirmed.bankReference()).isEqualTo("IFT0000020095400");
        assertThat(confirmed.closedAt()).isEqualTo(LATER);
    }

    @Test
    void confirmationOfASignedDocumentIsRecordedEvenPastTheDeadline() {
        Intent confirmed = awaiting().confirm(PaymentStatus.ACCEPTED, null, DEADLINE.plusSeconds(1));

        assertThat(confirmed.status()).isEqualTo(PaymentIntentStatus.CONFIRMED);
    }

    @Test
    void userCancellationClosesTheIntent() {
        Intent cancelled = awaiting().cancelByUser(LATER);

        assertThat(cancelled.status()).isEqualTo(PaymentIntentStatus.CANCELLED);
        assertThat(cancelled.closeReason()).isEqualTo(PaymentIntentCloseReason.USER_CANCELLED);
        assertThat(cancelled.closedAt()).isEqualTo(LATER);
    }

    @Test
    void newerIntentSupersedesTheWaitingOne() {
        Intent superseded = awaiting().supersede(LATER);

        assertThat(superseded.status()).isEqualTo(PaymentIntentStatus.CANCELLED);
        assertThat(superseded.closeReason()).isEqualTo(PaymentIntentCloseReason.SUPERSEDED);
        assertThat(superseded.closedAt()).isEqualTo(LATER);
    }

    @Test
    void intentExpiresAtItsDeadline() {
        Intent expired = awaiting().expire(DEADLINE);

        assertThat(expired.status()).isEqualTo(PaymentIntentStatus.EXPIRED);
        assertThat(expired.closeReason()).isEqualTo(PaymentIntentCloseReason.CONFIRMATION_TIMEOUT);
        assertThat(expired.closedAt()).isEqualTo(DEADLINE);
    }

    @Test
    void intentDoesNotExpireBeforeItsDeadline() {
        Intent intent = awaiting();

        assertThatIllegalStateException().isThrownBy(() -> intent.expire(DEADLINE.minusMillis(1)));
    }

    @Test
    void intentIsOverdueFromTheDeadlineOn() {
        Intent intent = awaiting();

        assertThat(intent.isOverdue(DEADLINE.minusMillis(1))).isFalse();
        assertThat(intent.isOverdue(DEADLINE)).isTrue();
        assertThat(intent.isOverdue(DEADLINE.plusMillis(1))).isTrue();
    }

    @Test
    void closedIntentIsNeverOverdue() {
        assertThat(awaiting().cancelByUser(LATER).isOverdue(DEADLINE.plusSeconds(1))).isFalse();
    }

    @Test
    void wrongOtpSpendsAnAttemptAndKeepsTheIntentWaiting() {
        Intent afterFirst = awaiting().registerWrongOtp(LATER);
        Intent afterSecond = afterFirst.registerWrongOtp(LATER);

        assertThat(afterFirst.otpAttemptsLeft()).isEqualTo(2);
        assertThat(afterFirst.status()).isEqualTo(PaymentIntentStatus.AWAITING_CONFIRMATION);
        assertThat(afterFirst.closedAt()).isNull();
        assertThat(afterSecond.otpAttemptsLeft()).isEqualTo(1);
        assertThat(afterSecond.status()).isEqualTo(PaymentIntentStatus.AWAITING_CONFIRMATION);
    }

    @Test
    void thirdWrongOtpFailsTheIntent() {
        Intent failed = awaiting().registerWrongOtp(LATER).registerWrongOtp(LATER).registerWrongOtp(LATER);

        assertThat(failed.status()).isEqualTo(PaymentIntentStatus.FAILED);
        assertThat(failed.closeReason()).isEqualTo(PaymentIntentCloseReason.OTP_ATTEMPTS_EXHAUSTED);
        assertThat(failed.otpAttemptsLeft()).isZero();
        assertThat(failed.closedAt()).isEqualTo(LATER);
    }

    @Test
    void bankRejectionFailsTheIntentAndKeepsTheAttempts() {
        Intent failed = awaiting().rejectByBank(LATER);

        assertThat(failed.status()).isEqualTo(PaymentIntentStatus.FAILED);
        assertThat(failed.closeReason()).isEqualTo(PaymentIntentCloseReason.BANK_REJECTED);
        assertThat(failed.otpAttemptsLeft()).isEqualTo(OTP_ATTEMPTS);
        assertThat(failed.closedAt()).isEqualTo(LATER);
    }

    @ParameterizedTest(name = "{0} intent refuses {2}")
    @MethodSource("transitionsFromFinalStatuses")
    void finalStatusIsNeverLeft(
            PaymentIntentStatus status, Intent closed, String transitionName, Function<Intent, Intent> transition) {
        PaymentErrorCode expected = status == PaymentIntentStatus.EXPIRED
                ? PaymentErrorCode.INTENT_EXPIRED
                : PaymentErrorCode.INTENT_ALREADY_FINAL;

        assertThatExceptionOfType(ApiException.class)
                .isThrownBy(() -> transition.apply(closed))
                .satisfies(refusal -> assertThat(refusal.errorCode()).isEqualTo(expected));
    }

    @Test
    void confirmableWhileWaitingWithTheShownRequisites() {
        Intent intent = awaiting();

        intent.requireConfirmable(DEADLINE.minusMillis(1), intent.requisitesHash());
    }

    @Test
    void notConfirmableFromTheDeadlineOn() {
        Intent intent = awaiting();

        assertRefused(() -> intent.requireConfirmable(DEADLINE, intent.requisitesHash()),
                PaymentErrorCode.INTENT_EXPIRED);
    }

    @Test
    void notConfirmableWithOtherRequisitesThanShown() {
        Intent intent = awaiting();

        assertRefused(() -> intent.requireConfirmable(LATER, "another-hash"), PaymentErrorCode.REQUISITES_MISMATCH);
    }

    @ParameterizedTest(name = "{0} intent is not confirmable")
    @MethodSource("closedIntents")
    void notConfirmableOnceClosed(PaymentIntentStatus status, Intent closed) {
        PaymentErrorCode expected = status == PaymentIntentStatus.EXPIRED
                ? PaymentErrorCode.INTENT_EXPIRED
                : PaymentErrorCode.INTENT_ALREADY_FINAL;

        assertRefused(() -> closed.requireConfirmable(LATER, closed.requisitesHash()), expected);
    }

    @Test
    void repeatedConfirmationIsRecognisedByStatusAndHash() {
        Intent waiting = awaiting();
        Intent confirmed = waiting.confirm(PaymentStatus.ACCEPTED, null, LATER);

        assertThat(confirmed.isConfirmedWith(confirmed.requisitesHash())).isTrue();
        assertThat(confirmed.isConfirmedWith("another-hash")).isFalse();
        assertThat(waiting.isConfirmedWith(waiting.requisitesHash())).isFalse();
    }

    @Test
    void contractViewCarriesEveryField() {
        Intent intent = awaiting().cancelByUser(LATER);

        assertThat(intent.toContract()).usingRecursiveComparison()
                .ignoringFields("intentId")
                .isEqualTo(intent);
        assertThat(intent.toContract().intentId()).isEqualTo(intent.id().toString());
    }

    static Stream<Arguments> transitionsFromFinalStatuses() {
        List<Arguments> transitions = List.of(
                transition("confirmation", intent -> intent.confirm(PaymentStatus.ACCEPTED, null, LATER)),
                transition("cancellation", intent -> intent.cancelByUser(LATER)),
                transition("superseding", intent -> intent.supersede(LATER)),
                transition("expiry", intent -> intent.expire(DEADLINE)),
                transition("a wrong OTP", intent -> intent.registerWrongOtp(LATER)),
                transition("bank rejection", intent -> intent.rejectByBank(LATER)));
        return closedIntents().flatMap(closed -> transitions.stream().map(transition -> Arguments.of(
                closed.get()[0], closed.get()[1], transition.get()[0], transition.get()[1])));
    }

    static Stream<Arguments> closedIntents() {
        return Stream.of(
                Arguments.of(PaymentIntentStatus.CONFIRMED, awaiting().confirm(PaymentStatus.ACCEPTED, null, LATER)),
                Arguments.of(PaymentIntentStatus.CANCELLED, awaiting().cancelByUser(LATER)),
                Arguments.of(PaymentIntentStatus.EXPIRED, awaiting().expire(DEADLINE)),
                Arguments.of(PaymentIntentStatus.FAILED, awaiting().rejectByBank(LATER)));
    }

    private static Arguments transition(String name, Function<Intent, Intent> transition) {
        return Arguments.of(name, transition);
    }

    private static void assertRefused(Runnable action, PaymentErrorCode expected) {
        assertThatExceptionOfType(ApiException.class)
                .isThrownBy(action::run)
                .satisfies(refusal -> assertThat(refusal.errorCode()).isEqualTo(expected));
    }

    private static Intent awaiting() {
        PaymentRequisites requisites = new PaymentRequisites(
                Money.parse("1250.00"), "BYN", "Оплата по договору № 12", "BY23BPSB30121962750139330010",
                new PaymentRecipient("ООО Альфа", "200000101", "BY02BPSB30121962750139330000",
                        "ОАО 'СБЕР БАНК' Г.МИНСК", "BPSBBY2X"));
        return Intent.awaitingConfirmation(
                UUID.fromString("7b0c1f0e-0000-4000-8000-000000000001"), 2000000020L, "chat-1", requisites, List.of(),
                List.of(), new BankDraft(20095400L, PaymentStatus.READY_TO_SIGN), OTP_ATTEMPTS, CREATED, TIME_TO_LIVE);
    }
}
