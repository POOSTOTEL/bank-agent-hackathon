package by.bankagent.payment.intent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNoException;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import by.bankagent.contracts.bankadapter.PaymentRecipient;
import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.payment.PaymentRequisites;
import by.bankagent.payment.PaymentProcessorErrorCode;
import by.bankagent.platform.error.ApiException;
import org.junit.jupiter.api.Test;

class IntentRecordTest {

    private static final Instant CLAIMED = Instant.parse("2026-12-01T10:01:00Z");
    private static final Duration CLAIM_TIMEOUT = Duration.ofSeconds(60);

    @Test
    void noSignatureIsInProgressWithoutAClaim() {
        IntentRecord unclaimed = new IntentRecord(intent(), null);

        assertThat(unclaimed.signatureInProgress(CLAIMED, CLAIM_TIMEOUT)).isFalse();
        assertThatNoException().isThrownBy(() -> unclaimed.requireNoSignatureInProgress(CLAIMED, CLAIM_TIMEOUT));
    }

    @Test
    void signatureIsInProgressUntilTheClaimTimesOut() {
        IntentRecord claimed = new IntentRecord(intent(), CLAIMED);

        assertThat(claimed.signatureInProgress(CLAIMED, CLAIM_TIMEOUT)).isTrue();
        assertThat(claimed.signatureInProgress(CLAIMED.plus(CLAIM_TIMEOUT).minusMillis(1), CLAIM_TIMEOUT)).isTrue();
        assertThat(claimed.signatureInProgress(CLAIMED.plus(CLAIM_TIMEOUT), CLAIM_TIMEOUT)).isFalse();
    }

    @Test
    void intentBeingSignedRefusesOtherChanges() {
        IntentRecord claimed = new IntentRecord(intent(), CLAIMED);

        assertThatExceptionOfType(ApiException.class)
                .isThrownBy(() -> claimed.requireNoSignatureInProgress(CLAIMED.plusSeconds(1), CLAIM_TIMEOUT))
                .satisfies(refusal -> assertThat(refusal.errorCode())
                        .isEqualTo(PaymentProcessorErrorCode.CONFIRMATION_IN_PROGRESS));
    }

    private static Intent intent() {
        PaymentRequisites requisites = new PaymentRequisites(
                Money.parse("10.00"), "BYN", "Оплата", "BY23BPSB30121962750139330010",
                new PaymentRecipient("ООО Альфа", "200000101", "BY02BPSB30121962750139330000", "Банк", "BPSBBY2X"));
        return Intent.awaitingConfirmation(UUID.fromString("7b0c1f0e-0000-4000-8000-000000000002"), 2000000020L, "chat-1", requisites, List.of(), List.of(),
                new BankDraft(1L, PaymentStatus.READY_TO_SIGN), 3, CLAIMED.minusSeconds(60), Duration.ofMinutes(5));
    }
}
