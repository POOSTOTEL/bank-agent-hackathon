package by.bankagent.agent.dialog;

import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import by.bankagent.agent.support.Fakes;
import by.bankagent.agent.support.IntegrationTest;
import by.bankagent.agent.support.LlmScript;
import by.bankagent.agent.support.TestData;
import by.bankagent.contracts.agent.AgentReply;
import by.bankagent.contracts.agent.DialogEventRequest;
import by.bankagent.contracts.agent.DialogEventType;
import by.bankagent.contracts.agent.StepType;
import by.bankagent.contracts.agent.TurnStatus;
import by.bankagent.contracts.agent.TurnStep;
import by.bankagent.contracts.agent.UiAction;
import by.bankagent.contracts.agent.UiActionType;
import by.bankagent.contracts.common.SourceRef;
import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.contracts.payment.PaymentIntentCloseReason;
import by.bankagent.contracts.payment.PaymentIntentStatus;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DialogEventTest extends IntegrationTest {

    @Test
    void confirmationIsRecordedAsAStepAndClosesThePendingPayment() throws Exception {
        preparePendingPayment("intent-1");
        PaymentIntent confirmed = TestData.intent("intent-1", chatId, PaymentIntentStatus.CONFIRMED, null, "IFT0000020099999");

        AgentReply reply = event(new DialogEventRequest(TestData.CLIENT_ID, chatId, DialogEventType.PAYMENT_CONFIRMED, confirmed));

        assertThat(reply.status()).isEqualTo(TurnStatus.COMPLETED);
        assertThat(reply.text()).isEqualTo(
                "Платёж подтверждён и принят банком: 840.50 BYN, получатель ООО Альфа. Референс банка: IFT0000020099999.");
        assertThat(reply.modelProfile()).isNull();
        assertThat(reply.actions()).containsExactly(new UiAction(UiActionType.UPDATE_PAYMENT_STATUS, confirmed));
        assertThat(reply.steps()).hasSize(1);
        TurnStep step = reply.steps().getFirst();
        assertThat(step.type()).isEqualTo(StepType.DIALOG_EVENT);
        assertThat(step.stepId()).isEqualTo(reply.turnId() + ":1");
        assertThat(step.arguments()).containsEntry("event", "PAYMENT_CONFIRMED").containsEntry("intentId", "intent-1");
        assertThat(step.sources()).containsExactly(SourceRef.paymentDocument(9100L, "IFT0000020099999"));
        assertThat(reply.facts()).hasSize(1);
        assertThat(reply.facts().getFirst().stepId()).isEqualTo(step.stepId());

        LlmScript next = llmScript().thenAnswers(LlmScript.answer("Платёж уже отправлен."));
        turn("Что с платежом?");
        assertThat(next.requests().getFirst().context().pendingPayment()).isNull();
        assertThat(next.requests().getFirst().messages().getFirst().content())
                .contains("\"kind\":\"PAYMENT_INTENT\"").contains("\"status\":\"CONFIRMED\"");

        AgentReply stored = reply(mockMvc.perform(
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/internal/v1/turns/" + reply.turnId())));
        assertThat(stored).isEqualTo(reply);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "PAYMENT_CANCELLED | CANCELLED | USER_CANCELLED | Платёж отменён: 840.50 BYN, получатель ООО Альфа. Черновик в банке не подписан и исполнен не будет.",
        "CONFIRMATION_EXPIRED | EXPIRED | CONFIRMATION_TIMEOUT | Срок подтверждения истёк: платёж 840.50 BYN получателю ООО Альфа не отправлен. Если он ещё нужен, подготовьте его заново.",
        "CONFIRMATION_FAILED | FAILED | OTP_ATTEMPTS_EXHAUSTED | Попытки ввода кода закончились: платёж 840.50 BYN получателю ООО Альфа не отправлен. Подготовьте его заново.",
        "CONFIRMATION_FAILED | FAILED | BANK_REJECTED | Банк отклонил подпись: платёж 840.50 BYN получателю ООО Альфа не отправлен. Проверьте реквизиты и подготовьте его заново."
    })
    void closingEventsTellTheUserThatNothingWasSent(
            DialogEventType type, PaymentIntentStatus status, PaymentIntentCloseReason reason, String expectedText)
            throws Exception {
        preparePendingPayment("intent-1");

        AgentReply reply = event(new DialogEventRequest(
                TestData.CLIENT_ID, chatId, type, TestData.intent("intent-1", chatId, status, reason, null)));

        assertThat(reply.text()).isEqualTo(expectedText);
        LlmScript next = llmScript().thenAnswers(LlmScript.answer("Понятно."));
        turn("Хорошо");
        assertThat(next.requests().getFirst().context().pendingPayment()).isNull();
    }

    @Test
    void replacedIntentDoesNotCloseTheNewOne() throws Exception {
        preparePendingPayment("intent-2");
        PaymentIntent superseded = TestData.intent(
                "intent-1", chatId, PaymentIntentStatus.CANCELLED, PaymentIntentCloseReason.SUPERSEDED, null);

        AgentReply reply = event(new DialogEventRequest(TestData.CLIENT_ID, chatId, DialogEventType.PAYMENT_SUPERSEDED, superseded));

        assertThat(reply.text()).isEqualTo(
                "Прежний черновик платежа (840.50 BYN, получатель ООО Альфа) заменён новым и больше не действует.");
        LlmScript next = llmScript().thenAnswers(LlmScript.answer("Новый черновик ждёт подтверждения."));
        turn("Что с платежом?");
        assertThat(next.requests().getFirst().context().pendingPayment().intentId()).isEqualTo("intent-2");
    }

    private void preparePendingPayment(String intentId) throws Exception {
        fakes.answers(post(urlPathEqualTo(Fakes.INTENTS)), TestData.awaitingIntent(intentId, chatId));
        llmScript()
                .thenCalls(LlmScript.call("call-0", "prepare_payment", Map.of("basedOnDocumentId", 9001)))
                .thenAnswers(LlmScript.answer("Черновик платежа подготовлен. Подтвердите отправку."));
        turn("Повтори платёж 9001");
        NEIGHBOURS.resetAll();
        fakes.glossaryFinds();
    }
}
