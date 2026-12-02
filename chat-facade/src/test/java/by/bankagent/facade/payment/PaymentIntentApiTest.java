package by.bankagent.facade.payment;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import by.bankagent.contracts.agent.UiAction;
import by.bankagent.contracts.agent.UiActionType;
import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.contracts.payment.PaymentIntentCloseReason;
import by.bankagent.contracts.payment.PaymentIntentStatus;
import by.bankagent.facade.support.FacadeIntegrationTest;
import by.bankagent.facade.support.Fixtures;
import com.github.tomakehurst.wiremock.client.WireMock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

@ExtendWith(OutputCaptureExtension.class)
class PaymentIntentApiTest extends FacadeIntegrationTest {

    private static final String INTENT_ID = "8d2c51f0-6b1e-4a43-9a52-3f1d7a0e9c21";
    private static final String OTP = "731905";
    private static final String INTENT_PATH = "/internal/v1/payment-intents/" + INTENT_ID;

    @Autowired
    private JdbcClient jdbc;

    /** Every test reuses the identifier of the intent; the facade remembers an intent it has reported. */
    @BeforeEach
    void forgetTheIntent() {
        jdbc.sql("delete from payment_intent_watch where intent_id = :intentId").param("intentId", INTENT_ID).update();
    }

    @Test
    void returnsWaitingIntentOfOwnChatWithoutTellingTheAgent() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        paymentProcessorHas(intent(chatId, PaymentIntentStatus.AWAITING_CONFIRMATION, null));

        JsonNode state = body(mvc.perform(intentRequest(authorization)).andExpect(status().isOk()).andReturn());

        assertConformsTo("PaymentIntentState", state);
        assertThat(state.get("intent").get("intentId").asString()).isEqualTo(INTENT_ID);
        assertThat(state.get("intent").get("requisites").get("amount").asString()).isEqualTo("1250.00");
        assertThat(state.get("eventMessages")).isEmpty();
        assertThat(AGENT.getAllServeEvents()).isEmpty();
    }

    @Test
    void reportsIntentOfAnotherClientAsMissingAndNeverConfirmsIt() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String foreignChat = createChat(signIn(Fixtures.OTHER_CLIENT_ID));
        PaymentIntent foreign = Fixtures.intent(INTENT_ID, Fixtures.OTHER_CLIENT_ID, foreignChat,
                PaymentIntentStatus.AWAITING_CONFIRMATION, null);
        paymentProcessorHas(foreign);

        JsonNode problem = body(mvc.perform(intentRequest(authorization)).andExpect(status().isNotFound()).andReturn());
        mvc.perform(confirmRequest(authorization, OTP)).andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/payment-intents/{id}/cancel", INTENT_ID).header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isNotFound());

        assertConformsTo("Problem", problem);
        assertThat(problem.get("code").asString()).isEqualTo("INTENT_NOT_FOUND");
        assertThat(PAYMENTS.findAll(postRequestedFor(WireMock.anyUrl()))).isEmpty();
    }

    @Test
    void reportsIntentWhoseChatBelongsToAnotherClientAsMissing() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String foreignChat = createChat(signIn(Fixtures.OTHER_CLIENT_ID));
        paymentProcessorHas(intent(foreignChat, PaymentIntentStatus.AWAITING_CONFIRMATION, null));

        mvc.perform(confirmRequest(authorization, OTP)).andExpect(status().isNotFound());

        assertThat(PAYMENTS.findAll(postRequestedFor(WireMock.anyUrl()))).isEmpty();
    }

    @Test
    void reportsExpiryToTheAgentExactlyOnceHoweverOftenItIsSeen() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        paymentProcessorHas(intent(chatId, PaymentIntentStatus.EXPIRED, PaymentIntentCloseReason.CONFIRMATION_TIMEOUT));
        agentAnswersEventWith(Fixtures.eventReply("event-1", "Срок подтверждения истёк, платёж не отправлен."));
        agentAnswersTurnWith(Fixtures.answer("turn-1", "Готово."));

        JsonNode first = body(mvc.perform(intentRequest(authorization)).andExpect(status().isOk()).andReturn());
        JsonNode second = body(mvc.perform(intentRequest(authorization)).andExpect(status().isOk()).andReturn());
        JsonNode exchange = sendMessage(authorization, chatId, "Что с платежом?");

        assertConformsTo("PaymentIntentState", first);
        assertThat(first.get("eventMessages")).hasSize(1);
        JsonNode eventMessage = first.get("eventMessages").get(0);
        assertThat(eventMessage.get("role").asString()).isEqualTo("SYSTEM_EVENT");
        assertThat(eventMessage.get("text").asString()).isEqualTo("Срок подтверждения истёк, платёж не отправлен.");
        assertThat(second.get("eventMessages")).isEmpty();
        assertThat(exchange.get("eventMessages")).isEmpty();
        AGENT.verify(1, postRequestedFor(urlEqualTo(EVENTS)));
        AGENT.verify(postRequestedFor(urlEqualTo(EVENTS))
                .withRequestBody(matchingJsonPath("$.type", equalTo("CONFIRMATION_EXPIRED")))
                .withRequestBody(matchingJsonPath("$.chatId", equalTo(chatId)))
                .withRequestBody(matchingJsonPath("$.paymentIntent.intentId", equalTo(INTENT_ID))));
    }

    @Test
    void reportsExpiryOfAShownIntentBeforeTheNextMessageAndOnlyOnce() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        PaymentIntent waiting = intent(chatId, PaymentIntentStatus.AWAITING_CONFIRMATION, null);
        agentAnswersTurnWith(Fixtures.answerWithPaymentCard("turn-1", waiting));
        sendMessage(authorization, chatId, "Заплати ООО Альфа как в прошлый раз");
        paymentProcessorHas(intent(chatId, PaymentIntentStatus.EXPIRED, PaymentIntentCloseReason.CONFIRMATION_TIMEOUT));
        agentAnswersEventWith(Fixtures.eventReply("event-1", "Срок подтверждения истёк."));
        agentAnswersTurnWith(Fixtures.answer("turn-2", "Подготовить платёж заново?"));

        JsonNode exchange = sendMessage(authorization, chatId, "Ну что там?");
        JsonNode next = sendMessage(authorization, chatId, "А теперь?");

        assertConformsTo("MessageExchange", exchange);
        assertThat(exchange.get("eventMessages")).hasSize(1);
        assertThat(exchange.get("eventMessages").get(0).get("text").asString()).isEqualTo("Срок подтверждения истёк.");
        assertThat(next.get("eventMessages")).isEmpty();
        AGENT.verify(1, postRequestedFor(urlEqualTo(EVENTS)));
        JsonNode history = body(mvc.perform(get("/api/v1/chats/{chatId}/messages", chatId)
                .header(HttpHeaders.AUTHORIZATION, authorization)).andExpect(status().isOk()).andReturn());
        assertThat(history.get("items").get(2).get("role").asString()).isEqualTo("SYSTEM_EVENT");
        assertThat(history.get("items").get(3).get("text").asString()).isEqualTo("Ну что там?");
    }

    @Test
    void reportsReplacementOfAShownIntentOnce() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        agentAnswersTurnWith(Fixtures.answerWithPaymentCard("turn-1",
                intent(chatId, PaymentIntentStatus.AWAITING_CONFIRMATION, null)));
        sendMessage(authorization, chatId, "Заплати ООО Альфа");
        paymentProcessorHas(intent(chatId, PaymentIntentStatus.CANCELLED, PaymentIntentCloseReason.SUPERSEDED));
        agentAnswersEventWith(Fixtures.eventReply("event-1", "Предыдущий черновик заменён новым."));
        agentAnswersTurnWith(Fixtures.answer("turn-2", "Хорошо."));

        sendMessage(authorization, chatId, "Нет, сумма 300");
        JsonNode card = body(mvc.perform(intentRequest(authorization)).andExpect(status().isOk()).andReturn());

        assertThat(card.get("eventMessages")).isEmpty();
        AGENT.verify(1, postRequestedFor(urlEqualTo(EVENTS)));
        AGENT.verify(postRequestedFor(urlEqualTo(EVENTS))
                .withRequestBody(matchingJsonPath("$.type", equalTo("PAYMENT_SUPERSEDED"))));
    }

    /** The turn that replaced the draft has said so itself: the UI gets the update, the chat gets no second message. */
    @Test
    void passesTheStatusUpdateOfAReplacedIntentToTheUiAndDoesNotReportTheReplacementAgain() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        agentAnswersTurnWith(Fixtures.answerWithPaymentCard("turn-1",
                intent(chatId, PaymentIntentStatus.AWAITING_CONFIRMATION, null)));
        sendMessage(authorization, chatId, "Заплати ООО Альфа");
        paymentProcessorHas(intent(chatId, PaymentIntentStatus.AWAITING_CONFIRMATION, null));
        PaymentIntent superseded = intent(chatId, PaymentIntentStatus.CANCELLED, PaymentIntentCloseReason.SUPERSEDED);
        PaymentIntent replacement = Fixtures.intent("5b0e7c1a-2f44-4f7e-8d0b-6c1e2a9f3d10", Fixtures.CLIENT_ID, chatId,
                PaymentIntentStatus.AWAITING_CONFIRMATION, null);
        agentAnswersTurnWith(Fixtures.answerWithActions("turn-2",
                "Черновик платежа подготовлен. Подтвердите отправку. Прежний черновик заменён новым.",
                new UiAction(UiActionType.UPDATE_PAYMENT_STATUS, superseded),
                new UiAction(UiActionType.SHOW_PAYMENT_CONFIRMATION, replacement)));

        JsonNode exchange = sendMessage(authorization, chatId, "Нет, сумма 300");
        paymentProcessorHas(superseded);
        agentAnswersTurnWith(Fixtures.answer("turn-3", "Хорошо."));
        JsonNode next = sendMessage(authorization, chatId, "Спасибо");

        assertConformsTo("MessageExchange", exchange);
        JsonNode actions = exchange.get("agentMessage").get("actions");
        assertThat(actions.get(0).get("type").asString()).isEqualTo("UPDATE_PAYMENT_STATUS");
        assertThat(actions.get(0).get("paymentIntent").get("intentId").asString()).isEqualTo(INTENT_ID);
        assertThat(actions.get(0).get("paymentIntent").get("status").asString()).isEqualTo("CANCELLED");
        assertThat(actions.get(1).get("type").asString()).isEqualTo("SHOW_PAYMENT_CONFIRMATION");
        assertThat(next.get("eventMessages")).isEmpty();
        AGENT.verify(0, postRequestedFor(urlEqualTo(EVENTS)));
    }

    @Test
    void confirmsWithTheCodeAndHashFromTheDialogAndTellsTheAgent() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        paymentProcessorHas(intent(chatId, PaymentIntentStatus.AWAITING_CONFIRMATION, null));
        PAYMENTS.stubFor(WireMock.post(urlEqualTo(INTENT_PATH + "/confirm")).willReturn(okJson(
                json.writeValueAsString(intent(chatId, PaymentIntentStatus.CONFIRMED, null)))));
        agentAnswersEventWith(Fixtures.eventReply("event-1", "Платёж подписан и принят банком."));

        JsonNode state = body(mvc.perform(confirmRequest(authorization, OTP)).andExpect(status().isOk()).andReturn());
        mvc.perform(intentRequest(authorization)).andExpect(status().isOk());

        assertConformsTo("PaymentIntentState", state);
        assertThat(state.get("intent").get("status").asString()).isEqualTo("CONFIRMED");
        assertThat(state.get("eventMessages").get(0).get("text").asString()).isEqualTo("Платёж подписан и принят банком.");
        PAYMENTS.verify(postRequestedFor(urlEqualTo(INTENT_PATH + "/confirm"))
                .withHeader("X-Client-Id", equalTo(Long.toString(Fixtures.CLIENT_ID)))
                .withRequestBody(equalToJson(json.writeValueAsString(
                        Map.of("otp", OTP, "requisitesHash", Fixtures.REQUISITES_HASH)))));
        AGENT.verify(1, postRequestedFor(urlEqualTo(EVENTS)));
        AGENT.verify(postRequestedFor(urlEqualTo(EVENTS))
                .withRequestBody(matchingJsonPath("$.type", equalTo("PAYMENT_CONFIRMED"))));
    }

    @Test
    void passesWrongCodeBackWithAttemptsLeftAndKeepsTheCodeOutOfLogsAndStorage(CapturedOutput output) throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        paymentProcessorHas(intent(chatId, PaymentIntentStatus.AWAITING_CONFIRMATION, null));
        PAYMENTS.stubFor(WireMock.post(urlEqualTo(INTENT_PATH + "/confirm"))
                .willReturn(problem(422, "OTP_INVALID", "Неверный код подтверждения.", false)
                        .withBody(json.writeValueAsString(Map.of("type", "about:blank", "title", "OTP_INVALID",
                                "status", 422, "detail", "Неверный код подтверждения.", "code", "OTP_INVALID",
                                "retryable", false, "attemptsLeft", 2)))));

        JsonNode problem = body(mvc.perform(confirmRequest(authorization, OTP))
                .andExpect(status().isUnprocessableContent()).andReturn());

        assertConformsTo("Problem", problem);
        assertThat(problem.get("code").asString()).isEqualTo("OTP_INVALID");
        assertThat(problem.get("attemptsLeft").asInt()).isEqualTo(2);
        assertThat(AGENT.getAllServeEvents()).isEmpty();
        assertThat(output.getAll()).doesNotContain(OTP);
        assertThat(jdbc.sql("select count(*) from chat_message where text like :otp or details::text like :otp")
                .param("otp", "%" + OTP + "%").query(Long.class).single()).isZero();
    }

    @Test
    void rejectsConfirmationWithoutCodeWithoutCallingThePaymentProcessor() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        paymentProcessorHas(intent(chatId, PaymentIntentStatus.AWAITING_CONFIRMATION, null));

        JsonNode problem = body(mvc.perform(post("/api/v1/payment-intents/{id}/confirm", INTENT_ID)
                        .header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"otp\": \"\", \"requisitesHash\": \"" + Fixtures.REQUISITES_HASH + "\"}"))
                .andExpect(status().isUnprocessableContent()).andReturn());

        assertThat(problem.get("code").asString()).isEqualTo("VALIDATION_FAILED");
        assertThat(problem.get("violations").get(0).get("field").asString()).isEqualTo("otp");
        assertThat(PAYMENTS.findAll(postRequestedFor(WireMock.anyUrl()))).isEmpty();
    }

    @Test
    void cancelsFromTheCardAndTellsTheAgentOnce() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        paymentProcessorHas(intent(chatId, PaymentIntentStatus.AWAITING_CONFIRMATION, null));
        PaymentIntent cancelled = intent(chatId, PaymentIntentStatus.CANCELLED, PaymentIntentCloseReason.USER_CANCELLED);
        PAYMENTS.stubFor(WireMock.post(urlEqualTo(INTENT_PATH + "/cancel"))
                .willReturn(okJson(json.writeValueAsString(cancelled))));
        agentAnswersEventWith(Fixtures.eventReply("event-1", "Платёж отменён."));

        JsonNode state = body(mvc.perform(post("/api/v1/payment-intents/{id}/cancel", INTENT_ID)
                .header(HttpHeaders.AUTHORIZATION, authorization)).andExpect(status().isOk()).andReturn());
        paymentProcessorHas(cancelled);
        JsonNode card = body(mvc.perform(intentRequest(authorization)).andExpect(status().isOk()).andReturn());

        assertConformsTo("PaymentIntentState", state);
        assertThat(state.get("intent").get("status").asString()).isEqualTo("CANCELLED");
        assertThat(state.get("eventMessages")).hasSize(1);
        assertThat(card.get("eventMessages")).isEmpty();
        AGENT.verify(1, postRequestedFor(urlEqualTo(EVENTS)));
        AGENT.verify(postRequestedFor(urlEqualTo(EVENTS))
                .withRequestBody(matchingJsonPath("$.type", equalTo("PAYMENT_CANCELLED"))));
    }

    @Test
    void storesReadableMessageWhenTheAgentDoesNotAnswerTheEvent() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        paymentProcessorHas(intent(chatId, PaymentIntentStatus.EXPIRED, PaymentIntentCloseReason.CONFIRMATION_TIMEOUT));
        AGENT.stubFor(WireMock.post(urlEqualTo(EVENTS))
                .willReturn(problem(503, "LLM_UNAVAILABLE", "Модель недоступна.", true)));

        JsonNode first = body(mvc.perform(intentRequest(authorization)).andExpect(status().isOk()).andReturn());
        JsonNode second = body(mvc.perform(intentRequest(authorization)).andExpect(status().isOk()).andReturn());

        JsonNode eventMessage = first.get("eventMessages").get(0);
        assertConformsTo("ChatMessage", eventMessage);
        assertThat(eventMessage.get("status").asString()).isEqualTo("FAILED");
        assertThat(eventMessage.get("text").asString()).isEqualTo("Срок подтверждения платежа истёк, документ не подписан. "
                + "Чтобы отправить платёж, попросите агента подготовить его заново.");
        assertThat(eventMessage.get("error").get("code").asString()).isEqualTo("LLM_UNAVAILABLE");
        assertThat(second.get("eventMessages")).isEmpty();
        AGENT.verify(1, postRequestedFor(urlEqualTo(EVENTS)));
    }

    private static PaymentIntent intent(String chatId, PaymentIntentStatus status, PaymentIntentCloseReason reason) {
        return Fixtures.intent(INTENT_ID, Fixtures.CLIENT_ID, chatId, status, reason);
    }

    private MockHttpServletRequestBuilder intentRequest(String authorization) {
        return get("/api/v1/payment-intents/{id}", INTENT_ID).header(HttpHeaders.AUTHORIZATION, authorization);
    }

    private MockHttpServletRequestBuilder confirmRequest(String authorization, String otp) {
        return post("/api/v1/payment-intents/{id}/confirm", INTENT_ID)
                .header(HttpHeaders.AUTHORIZATION, authorization)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("otp", otp, "requisitesHash", Fixtures.REQUISITES_HASH)));
    }
}
