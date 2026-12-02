package by.bankagent.payment.intent;

import static by.bankagent.payment.support.Bank.ACCOUNT_MAIN;
import static by.bankagent.payment.support.Bank.ALFA;
import static by.bankagent.payment.support.Bank.BANK_USER;
import static by.bankagent.payment.support.Bank.CLIENT;
import static by.bankagent.payment.support.Bank.OTHER_CLIENT;
import static by.bankagent.payment.support.PaymentApi.OTP;
import static by.bankagent.payment.support.PaymentFixture.payment;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import by.bankagent.contracts.audit.AuditEvent;
import by.bankagent.contracts.audit.AuditEventType;
import by.bankagent.contracts.audit.ErrorPayload;
import by.bankagent.contracts.audit.PaymentEventPayload;
import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.contracts.common.HeaderNames;
import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.contracts.payment.PaymentIntentCloseReason;
import by.bankagent.contracts.payment.PaymentIntentStatus;
import by.bankagent.contracts.payment.PaymentProcessorApi;
import by.bankagent.contracts.payment.PreparePaymentRequest;
import by.bankagent.payment.support.MutableClock;
import by.bankagent.payment.support.ServiceTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class PaymentConfirmationApiTest extends ServiceTest {

    private static final long SOURCE_DOCUMENT = 20095197L;
    private static final long DRAFT = 20095400L;
    private static final String REFERENCE = "IFT0000020095400";
    private static final String WRONG_OTP = "000000";
    private static final String CHAT = "chat-1";
    private static final int SIGNATURE_DELAY_MILLIS = 1500;

    private PaymentIntent intent;

    @BeforeEach
    void paymentIsPrepared() throws Exception {
        bank.hasClient(CLIENT, ACCOUNT_MAIN);
        bank.hasCounterparties(CLIENT, ALFA);
        bank.hasPayments(CLIENT, payment(SOURCE_DOCUMENT).build());
        bank.hasBalance(CLIENT, ACCOUNT_MAIN, "24950.00");
        bank.createsDraft(CLIENT, DRAFT);
        intent = api.prepared(CLIENT, new PreparePaymentRequest(CHAT, SOURCE_DOCUMENT, null, null, null, null, null, null, null));
        audit.clear();
    }

    @Test
    void signsTheDocumentAfterTheUsersOtp() throws Exception {
        bank.signs(CLIENT, DRAFT, REFERENCE);
        clock.advance(Duration.ofSeconds(40));

        PaymentIntent confirmed = api.intent(api.confirm(intent, CLIENT, OTP).andExpect(status().isOk()));

        assertThat(confirmed.status()).isEqualTo(PaymentIntentStatus.CONFIRMED);
        assertThat(confirmed.closeReason()).isNull();
        assertThat(confirmed.documentStatus()).isEqualTo(PaymentStatus.ACCEPTED);
        assertThat(confirmed.bankReference()).isEqualTo(REFERENCE);
        assertThat(confirmed.closedAt()).isEqualTo(MutableClock.START.plusSeconds(40));
        assertThat(confirmed.requisites()).isEqualTo(intent.requisites());
        assertThat(confirmed.requisitesHash()).isEqualTo(intent.requisitesHash());
        assertThat(api.current(intent.intentId(), CLIENT)).isEqualTo(confirmed);
        assertThat(bank.signatureRequests()).singleElement().satisfies(signature -> {
            assertThat(signature.getUrl())
                    .isEqualTo("/internal/v1/clients/" + CLIENT + "/payments/" + DRAFT + "/signature");
            assertThat(signature.getHeader(HeaderNames.IDEMPOTENCY_KEY)).isEqualTo(intent.intentId());
            assertThat(signature.getHeader(HeaderNames.USER_ID)).isEqualTo(Long.toString(BANK_USER));
            assertThat(signature.getBodyAsString()).isEqualTo("{\"otp\":\"" + OTP + "\"}");
        });
    }

    @Test
    void journalsTheConfirmation() throws Exception {
        bank.signs(CLIENT, DRAFT, REFERENCE);

        PaymentIntent confirmed = api.intent(api.confirm(intent, CLIENT, OTP).andExpect(status().isOk()));

        assertThat(audit.events()).singleElement().satisfies(event -> {
            assertThat(event.type()).isEqualTo(AuditEventType.PAYMENT_CONFIRMED);
            assertThat(event.clientId()).isEqualTo(CLIENT);
            assertThat(event.userId()).isEqualTo(BANK_USER);
            assertThat(event.chatId()).isEqualTo(CHAT);
            assertThat(event.payload()).isEqualTo(PaymentEventPayload.of(confirmed));
            assertThat(json.writeValueAsString(event.payload())).doesNotContain(OTP);
        });
        assertThat(transitions()).containsExactly(
                "null>AWAITING_CONFIRMATION:null", "AWAITING_CONFIRMATION>CONFIRMED:null");
    }

    @Test
    void repeatedConfirmationReturnsTheSameResultWithoutSigningAgain() throws Exception {
        bank.signs(CLIENT, DRAFT, REFERENCE);
        PaymentIntent first = api.intent(api.confirm(intent, CLIENT, OTP).andExpect(status().isOk()));
        clock.advance(Duration.ofMinutes(10));

        PaymentIntent second = api.intent(api.confirm(intent, CLIENT, OTP).andExpect(status().isOk()));

        assertThat(second).isEqualTo(first);
        assertThat(bank.signatureRequests()).hasSize(1);
        assertThat(audit.types()).containsExactly(AuditEventType.PAYMENT_CONFIRMED);
    }

    @Test
    void confirmedIntentRefusesAConfirmationOfOtherRequisites() throws Exception {
        bank.signs(CLIENT, DRAFT, REFERENCE);
        api.confirm(intent, CLIENT, OTP).andExpect(status().isOk());

        api.confirm(intent.intentId(), CLIENT, OTP, "another-hash")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INTENT_ALREADY_FINAL"));

        assertThat(bank.signatureRequests()).hasSize(1);
    }

    @Test
    void wrongOtpKeepsTheIntentWaitingWithOneAttemptLess() throws Exception {
        bank.signsOnlyWithOtp(CLIENT, DRAFT, OTP, REFERENCE);

        api.confirm(intent, CLIENT, WRONG_OTP)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("OTP_INVALID"))
                .andExpect(jsonPath("$.attemptsLeft").value(2))
                .andExpect(jsonPath("$.detail").value("Неверный код подтверждения. Осталось попыток: 2."));

        PaymentIntent waiting = api.current(intent.intentId(), CLIENT);
        assertThat(waiting.status()).isEqualTo(PaymentIntentStatus.AWAITING_CONFIRMATION);
        assertThat(waiting.otpAttemptsLeft()).isEqualTo(2);
        assertThat(waiting.documentStatus()).isEqualTo(PaymentStatus.READY_TO_SIGN);
        assertThat(audit.events()).isEmpty();
        assertThat(transitions()).containsExactly("null>AWAITING_CONFIRMATION:null");

        PaymentIntent confirmed = api.intent(api.confirm(intent, CLIENT, OTP).andExpect(status().isOk()));
        assertThat(confirmed.status()).isEqualTo(PaymentIntentStatus.CONFIRMED);
        assertThat(confirmed.otpAttemptsLeft()).isEqualTo(2);
    }

    @Test
    void thirdWrongOtpFailsTheIntent() throws Exception {
        bank.signsOnlyWithOtp(CLIENT, DRAFT, OTP, REFERENCE);

        api.confirm(intent, CLIENT, WRONG_OTP).andExpect(jsonPath("$.attemptsLeft").value(2));
        api.confirm(intent, CLIENT, WRONG_OTP).andExpect(jsonPath("$.attemptsLeft").value(1));
        api.confirm(intent, CLIENT, WRONG_OTP)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("OTP_INVALID"))
                .andExpect(jsonPath("$.attemptsLeft").value(0))
                .andExpect(jsonPath("$.detail").value("Неверный код подтверждения. Попытки закончились, платёж не "
                        + "отправлен. Подготовьте платёж заново."));

        PaymentIntent failed = api.current(intent.intentId(), CLIENT);
        assertThat(failed.status()).isEqualTo(PaymentIntentStatus.FAILED);
        assertThat(failed.closeReason()).isEqualTo(PaymentIntentCloseReason.OTP_ATTEMPTS_EXHAUSTED);
        assertThat(failed.otpAttemptsLeft()).isZero();
        assertThat(failed.closedAt()).isEqualTo(MutableClock.START);
        assertThat(failed.documentStatus()).isEqualTo(PaymentStatus.READY_TO_SIGN);
        assertThat(transitions()).containsExactly(
                "null>AWAITING_CONFIRMATION:null", "AWAITING_CONFIRMATION>FAILED:OTP_ATTEMPTS_EXHAUSTED");
        assertThat(audit.events()).singleElement().satisfies(event -> {
            assertThat(event.type()).isEqualTo(AuditEventType.ERROR);
            assertThat(event.clientId()).isEqualTo(CLIENT);
            assertThat(event.chatId()).isEqualTo(CHAT);
            assertThat(event.payload()).isEqualTo(new ErrorPayload("OTP_INVALID",
                    "Неверный код подтверждения. Попытки закончились, платёж не отправлен. Подготовьте платёж заново.",
                    422, false, "confirm_payment_intent " + intent.intentId()));
        });

        api.confirm(intent, CLIENT, OTP)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INTENT_ALREADY_FINAL"));
        assertThat(bank.signatureRequests()).hasSize(3);
    }

    @Test
    void confirmsJustBeforeTheDeadline() throws Exception {
        bank.signs(CLIENT, DRAFT, REFERENCE);
        clock.advance(Duration.ofMinutes(5).minusMillis(1));

        api.confirm(intent, CLIENT, OTP).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    @Test
    void rejectsConfirmationAfterIntentExpired() throws Exception {
        bank.signs(CLIENT, DRAFT, REFERENCE);
        clock.advance(Duration.ofMinutes(5));

        api.confirm(intent, CLIENT, OTP)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INTENT_EXPIRED"))
                .andExpect(jsonPath("$.detail")
                        .value("Срок подтверждения истёк, платёж не отправлен. Подготовьте платёж заново."));

        assertThat(bank.signatureRequests()).isEmpty();
        PaymentIntent expired = api.current(intent.intentId(), CLIENT);
        assertThat(expired.status()).isEqualTo(PaymentIntentStatus.EXPIRED);
        assertThat(expired.closeReason()).isEqualTo(PaymentIntentCloseReason.CONFIRMATION_TIMEOUT);
        assertThat(audit.types()).containsExactly(AuditEventType.CONFIRMATION_EXPIRED);
    }

    @Test
    void rejectsConfirmationAfterCancellation() throws Exception {
        bank.signs(CLIENT, DRAFT, REFERENCE);
        api.cancel(intent.intentId(), CLIENT).andExpect(status().isOk());

        api.confirm(intent, CLIENT, OTP)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INTENT_ALREADY_FINAL"));

        assertThat(bank.signatureRequests()).isEmpty();
        assertThat(api.current(intent.intentId(), CLIENT).status()).isEqualTo(PaymentIntentStatus.CANCELLED);
    }

    /** The card of a replaced draft may still be on the screen: its OTP must not sign anything. */
    @Test
    void rejectsConfirmationOfAnIntentReplacedByANewerDraft() throws Exception {
        bank.signs(CLIENT, DRAFT, REFERENCE);
        PaymentIntent newer = api.prepared(CLIENT, new PreparePaymentRequest(
                CHAT, SOURCE_DOCUMENT, null, null, null, null, null, null, "turn-2"));

        api.confirm(intent, CLIENT, OTP)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INTENT_ALREADY_FINAL"));

        assertThat(bank.signatureRequests()).isEmpty();
        PaymentIntent replaced = api.current(intent.intentId(), CLIENT);
        assertThat(replaced.status()).isEqualTo(PaymentIntentStatus.CANCELLED);
        assertThat(replaced.closeReason()).isEqualTo(PaymentIntentCloseReason.SUPERSEDED);
        assertThat(api.current(newer.intentId(), CLIENT).status()).isEqualTo(PaymentIntentStatus.AWAITING_CONFIRMATION);
    }

    @Test
    void rejectsConfirmationOfRequisitesTheUserWasNotShown() throws Exception {
        bank.signs(CLIENT, DRAFT, REFERENCE);

        api.confirm(intent.intentId(), CLIENT, OTP, "0".repeat(64))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REQUISITES_MISMATCH"));

        assertThat(bank.signatureRequests()).isEmpty();
        PaymentIntent waiting = api.current(intent.intentId(), CLIENT);
        assertThat(waiting.status()).isEqualTo(PaymentIntentStatus.AWAITING_CONFIRMATION);
        assertThat(waiting.otpAttemptsLeft()).isEqualTo(3);
    }

    @Test
    void rejectsConfirmationByAnotherClient() throws Exception {
        bank.signs(CLIENT, DRAFT, REFERENCE);

        api.confirm(intent, OTHER_CLIENT, OTP)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        assertThat(bank.signatureRequests()).isEmpty();
        assertThat(api.current(intent.intentId(), CLIENT).status())
                .isEqualTo(PaymentIntentStatus.AWAITING_CONFIRMATION);
    }

    @Test
    void rejectsConfirmationOfAnUnknownIntent() throws Exception {
        api.confirm(UUID.fromString("7b0c1f0e-0000-4000-8000-00000000dead").toString(), CLIENT, OTP,
                        intent.requisitesHash())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("INTENT_NOT_FOUND"));

        assertThat(bank.signatureRequests()).isEmpty();
    }

    @Test
    void rejectsConfirmationWithoutOtpOrHash() throws Exception {
        api.confirm(intent.intentId(), CLIENT, " ", intent.requisitesHash())
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        api.confirm(intent.intentId(), CLIENT, OTP, "")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        assertThat(bank.signatureRequests()).isEmpty();
    }

    @Test
    void rejectsConfirmationWithoutTheBankUser() throws Exception {
        mockMvc.perform(post(PaymentProcessorApi.PAYMENT_INTENT_CONFIRM, intent.intentId())
                        .header(HeaderNames.CLIENT_ID, CLIENT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"otp\":\"" + OTP + "\",\"requisitesHash\":\"" + intent.requisitesHash() + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));

        assertThat(bank.signatureRequests()).isEmpty();
        assertThat(api.current(intent.intentId(), CLIENT).status())
                .isEqualTo(PaymentIntentStatus.AWAITING_CONFIRMATION);
    }

    @Test
    void unavailableBankLeavesTheIntentWaitingForAnotherTry() throws Exception {
        bank.refusesSignature(CLIENT, DRAFT, CommonErrorCode.BANK_UNAVAILABLE);

        api.confirm(intent, CLIENT, OTP)
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("BANK_UNAVAILABLE"))
                .andExpect(jsonPath("$.retryable").value(true));

        PaymentIntent waiting = api.current(intent.intentId(), CLIENT);
        assertThat(waiting.status()).isEqualTo(PaymentIntentStatus.AWAITING_CONFIRMATION);
        assertThat(waiting.otpAttemptsLeft()).isEqualTo(3);
        assertThat(audit.events()).isEmpty();

        bank.signs(CLIENT, DRAFT, REFERENCE);
        api.confirm(intent, CLIENT, OTP).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFIRMED"));
        assertThat(bank.signatureRequests())
                .extracting(signature -> signature.getHeader(HeaderNames.IDEMPOTENCY_KEY))
                .containsExactly(intent.intentId(), intent.intentId());
    }

    @Test
    void bankRefusalThatARetryCannotFixFailsTheIntent() throws Exception {
        bank.refusesSignature(CLIENT, DRAFT, CommonErrorCode.DOCUMENT_STATE_CONFLICT);

        api.confirm(intent, CLIENT, OTP)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DOCUMENT_STATE_CONFLICT"));

        PaymentIntent failed = api.current(intent.intentId(), CLIENT);
        assertThat(failed.status()).isEqualTo(PaymentIntentStatus.FAILED);
        assertThat(failed.closeReason()).isEqualTo(PaymentIntentCloseReason.BANK_REJECTED);
        assertThat(failed.otpAttemptsLeft()).isEqualTo(3);
        assertThat(transitions()).containsExactly(
                "null>AWAITING_CONFIRMATION:null", "AWAITING_CONFIRMATION>FAILED:BANK_REJECTED");
        assertThat(audit.events()).extracting(AuditEvent::type, AuditEvent::payload).containsExactly(
                tuple(AuditEventType.ERROR, new ErrorPayload(
                        "DOCUMENT_STATE_CONFLICT", "Текст ошибки DOCUMENT_STATE_CONFLICT", 409, false,
                        "confirm_payment_intent " + intent.intentId())));
    }

    @Test
    void concurrentConfirmationsSignTheDocumentOnce() throws Exception {
        bank.signsAfter(CLIENT, DRAFT, REFERENCE, SIGNATURE_DELAY_MILLIS);
        CountDownLatch start = new CountDownLatch(1);
        Callable<Integer> confirmation = () -> {
            start.await();
            return api.confirm(intent, CLIENT, OTP).andReturn().getResponse().getStatus();
        };

        List<Integer> statuses;
        try (ExecutorService users = Executors.newFixedThreadPool(2)) {
            Future<Integer> first = users.submit(confirmation);
            Future<Integer> second = users.submit(confirmation);
            start.countDown();
            statuses = List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS));
        }

        assertThat(bank.signatureRequests()).hasSize(1);
        assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        assertThat(api.current(intent.intentId(), CLIENT).status()).isEqualTo(PaymentIntentStatus.CONFIRMED);
        assertThat(audit.types()).containsExactly(AuditEventType.PAYMENT_CONFIRMED);
    }

    @Test
    void intentBeingSignedCanBeNeitherCancelledNorSupersededNorExpired() throws Exception {
        bank.signsAfter(CLIENT, DRAFT, REFERENCE, SIGNATURE_DELAY_MILLIS);
        clock.advance(Duration.ofMinutes(4).plusSeconds(50));

        try (ExecutorService user = Executors.newSingleThreadExecutor()) {
            Future<Integer> confirmation =
                    user.submit(() -> api.confirm(intent, CLIENT, OTP).andReturn().getResponse().getStatus());
            awaitSignatureRequest();
            // Past the confirmation deadline, yet well within the signature claim timeout of the configuration.
            clock.advance(Duration.ofSeconds(20));

            api.cancel(intent.intentId(), CLIENT)
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("CONFIRMATION_IN_PROGRESS"))
                    .andExpect(jsonPath("$.retryable").value(true));
            api.prepare(CLIENT, new PreparePaymentRequest(CHAT, SOURCE_DOCUMENT, null, null, null, null, null, null, null))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("CONFIRMATION_IN_PROGRESS"));
            api.read(intent.intentId(), CLIENT).andExpect(jsonPath("$.status").value("AWAITING_CONFIRMATION"));

            assertThat(confirmation.get(30, TimeUnit.SECONDS)).isEqualTo(200);
        }

        assertThat(api.current(intent.intentId(), CLIENT).status()).isEqualTo(PaymentIntentStatus.CONFIRMED);
        assertThat(bank.draftRequests()).hasSize(1);
    }

    private void awaitSignatureRequest() throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (NEIGHBOURS.getAllServeEvents().stream()
                .noneMatch(served -> served.getRequest().getUrl().endsWith("/signature"))) {
            assertThat(System.nanoTime()).as("the signature request reached the bank").isLessThan(deadline);
            Thread.sleep(20);
        }
    }

    private List<String> transitions() {
        return jdbc.sql("""
                        SELECT coalesce(from_status, 'null') || '>' || to_status || ':' || coalesce(close_reason, 'null')
                          FROM payment_intent_event
                         WHERE intent_id = CAST(:intentId AS uuid)
                         ORDER BY id
                        """)
                .param("intentId", intent.intentId())
                .query(String.class)
                .list();
    }
}
