package by.bankagent.payment.intent;

import static by.bankagent.payment.support.Bank.ACCOUNT_MAIN;
import static by.bankagent.payment.support.Bank.ALFA;
import static by.bankagent.payment.support.Bank.CLIENT;
import static by.bankagent.payment.support.Bank.OTHER_CLIENT;
import static by.bankagent.payment.support.PaymentFixture.payment;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;

import by.bankagent.contracts.audit.AuditEventType;
import by.bankagent.contracts.audit.PaymentEventPayload;
import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.contracts.payment.PaymentIntentCloseReason;
import by.bankagent.contracts.payment.PaymentIntentStatus;
import by.bankagent.contracts.payment.PaymentProcessorApi;
import by.bankagent.contracts.payment.PreparePaymentRequest;
import by.bankagent.payment.support.MutableClock;
import by.bankagent.payment.support.PaymentApi;
import by.bankagent.payment.support.ServiceTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

class PaymentIntentLifecycleApiTest extends ServiceTest {

    private static final long SOURCE_DOCUMENT = 20095197L;
    private static final long DRAFT = 20095400L;
    private static final String CHAT = "chat-1";
    private static final String OTHER_CHAT = "chat-2";

    @Autowired
    private PaymentIntents intents;

    private PaymentIntent intent;

    @BeforeEach
    void paymentIsPrepared() throws Exception {
        bank.hasClient(CLIENT, ACCOUNT_MAIN);
        bank.hasCounterparties(CLIENT, ALFA);
        bank.hasPayments(CLIENT, payment(SOURCE_DOCUMENT).build());
        bank.hasBalance(CLIENT, ACCOUNT_MAIN, "24950.00");
        bank.createsDraft(CLIENT, DRAFT);
        intent = prepareIn(CHAT);
        audit.clear();
    }

    @Test
    void userCancelsTheWaitingIntent() throws Exception {
        clock.advance(Duration.ofSeconds(30));

        PaymentIntent cancelled = api.intent(api.cancel(intent.intentId(), CLIENT).andExpect(status().isOk()));

        assertThat(cancelled.status()).isEqualTo(PaymentIntentStatus.CANCELLED);
        assertThat(cancelled.closeReason()).isEqualTo(PaymentIntentCloseReason.USER_CANCELLED);
        assertThat(cancelled.closedAt()).isEqualTo(MutableClock.START.plusSeconds(30));
        assertThat(audit.events()).singleElement().satisfies(event -> {
            assertThat(event.type()).isEqualTo(AuditEventType.PAYMENT_CANCELLED);
            assertThat(event.payload()).isEqualTo(PaymentEventPayload.of(cancelled));
        });
        assertThat(bank.signatureRequests()).isEmpty();
    }

    @Test
    void repeatedCancellationReturnsTheCancelledIntentAndJournalsOnce() throws Exception {
        PaymentIntent first = api.intent(api.cancel(intent.intentId(), CLIENT).andExpect(status().isOk()));
        clock.advance(Duration.ofMinutes(1));

        PaymentIntent second = api.intent(api.cancel(intent.intentId(), CLIENT).andExpect(status().isOk()));

        assertThat(second).isEqualTo(first);
        assertThat(audit.types()).containsExactly(AuditEventType.PAYMENT_CANCELLED);
    }

    @Test
    void overdueIntentCannotBeCancelled() throws Exception {
        clock.advance(Duration.ofMinutes(5));

        api.cancel(intent.intentId(), CLIENT)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INTENT_EXPIRED"));

        assertThat(api.current(intent.intentId(), CLIENT).status()).isEqualTo(PaymentIntentStatus.EXPIRED);
    }

    @Test
    void anotherClientCanNeitherReadNorCancelTheIntent() throws Exception {
        api.read(intent.intentId(), OTHER_CLIENT)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        api.cancel(intent.intentId(), OTHER_CLIENT)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        assertThat(api.current(intent.intentId(), CLIENT).status())
                .isEqualTo(PaymentIntentStatus.AWAITING_CONFIRMATION);
    }

    @Test
    void expiryTaskClosesOnlyOverdueIntents() throws Exception {
        clock.advance(Duration.ofMinutes(5).minusMillis(1));
        assertThat(intents.expireOverdueIntents()).isZero();

        clock.advance(Duration.ofMillis(1));
        assertThat(intents.expireOverdueIntents()).isEqualTo(1);
        assertThat(intents.expireOverdueIntents()).isZero();

        PaymentIntent expired = api.current(intent.intentId(), CLIENT);
        assertThat(expired.status()).isEqualTo(PaymentIntentStatus.EXPIRED);
        assertThat(expired.closeReason()).isEqualTo(PaymentIntentCloseReason.CONFIRMATION_TIMEOUT);
        assertThat(expired.closedAt()).isEqualTo(MutableClock.START.plus(Duration.ofMinutes(5)));
        assertThat(audit.types()).containsExactly(AuditEventType.CONFIRMATION_EXPIRED);
        assertThat(bank.signatureRequests()).isEmpty();
    }

    @Test
    void readingAnOverdueIntentShowsItExpired() throws Exception {
        clock.advance(Duration.ofMinutes(6));

        api.read(intent.intentId(), CLIENT)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EXPIRED"))
                .andExpect(jsonPath("$.closeReason").value("CONFIRMATION_TIMEOUT"));
    }

    @Test
    void listsIntentsOfTheChatNewestFirstAndByStatus() throws Exception {
        clock.advance(Duration.ofSeconds(1));
        PaymentIntent inOtherChat = prepareIn(OTHER_CHAT);
        clock.advance(Duration.ofSeconds(1));
        PaymentIntent newer = prepareIn(CHAT);

        list("?chatId=" + CHAT)
                .andExpect(jsonPath("$.items[*].intentId").value(contains(newer.intentId(), intent.intentId())))
                .andExpect(jsonPath("$.items[1].closeReason").value("SUPERSEDED"));
        list("?status=AWAITING_CONFIRMATION")
                .andExpect(jsonPath("$.items[*].intentId").value(
                        contains(newer.intentId(), inOtherChat.intentId())));
        list("?chatId=" + CHAT + "&status=EXPIRED")
                .andExpect(jsonPath("$.items").value(empty()));
    }

    @Test
    void listShowsOverdueIntentsAsExpired() throws Exception {
        clock.advance(Duration.ofMinutes(5));

        list("?status=AWAITING_CONFIRMATION").andExpect(jsonPath("$.items").value(empty()));
        list("").andExpect(jsonPath("$.items[0].status").value("EXPIRED"));
    }

    @Test
    void unknownIntentIsNotFound() throws Exception {
        api.read("8a3f1c52-5a4e-4c0e-9e7a-1f2b3c4d5e6f", CLIENT)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("INTENT_NOT_FOUND"));
    }

    private PaymentIntent prepareIn(String chatId) throws Exception {
        return api.prepared(CLIENT, new PreparePaymentRequest(chatId, SOURCE_DOCUMENT, null, null, null, null, null, null, null));
    }

    private ResultActions list(String query) throws Exception {
        return mockMvc.perform(PaymentApi.asUser(CLIENT,
                        get(PaymentProcessorApi.CLIENT_PAYMENT_INTENTS.replace("{clientId}", Long.toString(CLIENT))
                                + query)))
                .andExpect(status().isOk());
    }
}
