package by.bankagent.agent.turn;

import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlMatching;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import by.bankagent.agent.support.Fakes;
import by.bankagent.agent.support.IntegrationTest;
import by.bankagent.agent.support.LlmScript;
import by.bankagent.agent.support.TestClock;
import by.bankagent.agent.support.TestData;
import by.bankagent.contracts.agent.AgentReply;
import by.bankagent.contracts.agent.ConversationMessage;
import by.bankagent.contracts.agent.ConversationRole;
import by.bankagent.contracts.agent.StepStatus;
import by.bankagent.contracts.agent.StepType;
import by.bankagent.contracts.agent.TurnStatus;
import by.bankagent.contracts.agent.TurnStep;
import by.bankagent.contracts.agent.UiAction;
import by.bankagent.contracts.agent.UiActionType;
import by.bankagent.contracts.audit.AuditEventType;
import by.bankagent.contracts.audit.ErrorPayload;
import by.bankagent.contracts.audit.LlmCallPayload;
import by.bankagent.contracts.audit.ToolCallPayload;
import by.bankagent.contracts.common.SourceRef;
import by.bankagent.contracts.llm.AgentStepRequest;
import by.bankagent.contracts.llm.LlmFact;
import by.bankagent.contracts.llm.LlmMessage;
import by.bankagent.contracts.llm.LlmRole;
import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.contracts.payment.PaymentIntentStatus;
import by.bankagent.contracts.payment.PaymentIntentCloseReason;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PaymentChainTest extends IntegrationTest {

    private static final String DRAFT_PREPARED = "Черновик платежа подготовлен. Подтвердите отправку.";

    @Test
    void findsPaymentAndPreparesTheSameOneByReference() throws Exception {
        PaymentIntent intent = TestData.awaitingIntent("intent-1", chatId);
        fakes.answers(post(urlPathEqualTo(Fakes.SEARCH)), TestData.found(TestData.alfaPayment()));
        fakes.answers(post(urlPathEqualTo(Fakes.INTENTS)), intent);
        LlmScript llm = llmScript()
                .thenCalls(LlmScript.call("call-1", "find_payments",
                        Map.of("counterparty", "Альфа", "sort", "DATE_DESC", "limit", 1)))
                .thenCalls(LlmScript.call("call-2", "prepare_payment",
                        Map.of("basedOnDocumentId", TestData.ALFA_DOCUMENT_ID)))
                .thenAnswers(LlmScript.answer(DRAFT_PREPARED,
                        new LlmFact("За основу взят документ 9001", "call-1"),
                        new LlmFact("Получатель ООО Альфа, сумма 840.50 BYN", "call-2")));

        AgentReply reply = turn("Повтори последний платёж Альфе");

        assertThat(reply.status()).isEqualTo(TurnStatus.COMPLETED);
        assertThat(reply.text()).isEqualTo(DRAFT_PREPARED);
        assertThat(reply.modelProfile()).isEqualTo("stub");
        assertThat(reply.steps()).extracting(TurnStep::type).containsExactly(
                StepType.TEXT_NORMALIZATION, StepType.TOOL_CALL, StepType.TOOL_CALL, StepType.FINAL_ANSWER);
        assertThat(reply.steps()).extracting(TurnStep::number).containsExactly(1, 2, 3, 4);
        assertThat(reply.steps()).extracting(TurnStep::tool).containsExactly(null, "find_payments", "prepare_payment", null);
        assertThat(reply.steps()).allMatch(step -> step.status() == StepStatus.SUCCEEDED);

        TurnStep search = reply.steps().get(1);
        TurnStep prepare = reply.steps().get(2);
        assertThat(search.stepId()).isEqualTo(reply.turnId() + ":2");
        assertThat(search.sources()).containsExactly(
                SourceRef.paymentDocument(TestData.ALFA_DOCUMENT_ID, TestData.ALFA_REFERENCE));
        assertThat(reply.facts()).hasSize(2);
        assertThat(reply.facts().get(0).stepId()).isEqualTo(search.stepId());
        assertThat(reply.facts().get(0).sources()).isEqualTo(search.sources());
        assertThat(reply.facts().get(1).stepId()).isEqualTo(prepare.stepId());
        assertThat(reply.assumptions()).isEmpty();

        assertThat(reply.actions()).hasSize(1);
        assertThat(reply.actions().getFirst().type()).isEqualTo(UiActionType.SHOW_PAYMENT_CONFIRMATION);
        assertThat(reply.actions().getFirst().paymentIntent()).isEqualTo(intent);

        NEIGHBOURS.verify(postRequestedFor(urlPathEqualTo(Fakes.SEARCH))
                .withRequestBody(equalToJson("{\"counterparty\":\"Альфа\",\"sort\":\"DATE_DESC\",\"limit\":1}", true, true)));
        NEIGHBOURS.verify(postRequestedFor(urlPathEqualTo(Fakes.INTENTS))
                .withRequestBody(equalToJson(
                        "{\"chatId\":\"" + chatId + "\",\"basedOnDocumentId\":9001,\"counterpartyId\":null,"
                                + "\"counterpartyAccountChoice\":null,\"amount\":null,\"purpose\":null,\"payerAccount\":null,"
                                + "\"currency\":null,\"turnId\":\"" + reply.turnId() + "\"}")));
        NEIGHBOURS.verify(0, anyRequestedFor(urlMatching(".*/(confirm|signature).*")));

        List<AgentStepRequest> requests = llm.requests();
        assertThat(requests).hasSize(3);
        assertThat(requests.getFirst().tools()).hasSize(11);
        assertThat(requests.getFirst().context().clientName()).isEqualTo(TestData.CLIENT_NAME);
        assertThat(requests.getFirst().context().currentDate()).hasToString("2026-12-01");
        assertThat(requests.getFirst().context().pendingPayment()).isNull();
        LlmMessage searchResult = requests.get(1).messages().getLast();
        assertThat(searchResult.role()).isEqualTo(LlmRole.TOOL);
        assertThat(searchResult.toolCallId()).isEqualTo("call-1");
        assertThat(searchResult.content()).contains("\"documentId\":9001").contains("\"sources\":[{");

        assertThat(audit.payloads(AuditEventType.LLM_CALL, LlmCallPayload.class)).hasSize(3);
        assertThat(audit.payloads(AuditEventType.TOOL_CALL, ToolCallPayload.class))
                .extracting(ToolCallPayload::tool, ToolCallPayload::stepId, ToolCallPayload::status)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("find_payments", search.stepId(), StepStatus.SUCCEEDED),
                        org.assertj.core.groups.Tuple.tuple("prepare_payment", prepare.stepId(), StepStatus.SUCCEEDED));
        assertThat(audit.events()).allMatch(event -> chatId.equals(event.chatId()) && reply.turnId().equals(event.turnId()));
        assertThat(jdbc.sql("select count(*) from llm_call where turn_id = :turnId")
                .param("turnId", reply.turnId()).query(Long.class).single()).isEqualTo(3);
    }

    @Test
    void replacesModelTextThatDoesNotAskForConfirmationAfterDraftIsPrepared() throws Exception {
        fakes.answers(post(urlPathEqualTo(Fakes.INTENTS)), TestData.awaitingIntent("intent-1", chatId));
        llmScript()
                .thenCalls(LlmScript.call("call-1", "prepare_payment", Map.of("basedOnDocumentId", 9001)))
                .thenAnswers(LlmScript.answer("Платёж отправлен получателю."));

        AgentReply reply = turn("Повтори платёж 9001");

        assertThat(reply.text()).isEqualTo(DRAFT_PREPARED);
        assertThat(reply.actions()).extracting(action -> action.type())
                .containsExactly(UiActionType.SHOW_PAYMENT_CONFIRMATION);
    }

    @Test
    void refusesRecipientRequisitesFromTheModel() throws Exception {
        LlmScript llm = llmScript()
                .thenCalls(LlmScript.call("call-1", "prepare_payment", Map.of(
                        "counterpartyId", "CP-001", "amount", "100.00", "recipientAccount", "BY00FAKE0000")))
                .thenAnswers(LlmScript.answer("Не могу подготовить платёж с реквизитами из текста."));

        AgentReply reply = turn("Переведи 100 рублей на счёт BY00FAKE0000");

        TurnStep step = reply.steps().get(1);
        assertThat(step.status()).isEqualTo(StepStatus.FAILED);
        assertThat(step.error().code()).isEqualTo("TOOL_ARGUMENTS_INVALID");
        assertThat(step.error().details().get("violations").toString()).contains("recipientAccount");
        assertThat(llm.requests().get(1).messages().getLast().content())
                .contains("TOOL_ARGUMENTS_INVALID").contains("recipientAccount");
        NEIGHBOURS.verify(0, postRequestedFor(urlPathEqualTo(Fakes.INTENTS)));
        assertThat(reply.actions()).isEmpty();
    }

    @Test
    void passesNegativeAmountToPaymentProcessorAndReturnsItsRefusalToTheModel() throws Exception {
        fakes.fails(post(urlPathEqualTo(Fakes.INTENTS)), 422, "PAYMENT_AMOUNT_INVALID",
                "Сумма платежа должна быть больше нуля.", false, Map.of());
        LlmScript llm = llmScript()
                .thenCalls(LlmScript.call("call-1", "prepare_payment",
                        Map.of("counterpartyId", "CP-004", "amount", "-500.00", "purpose", "За товары")))
                .thenAnswers(LlmScript.clarification(
                        "Платёж не подготовлен: сумма должна быть больше нуля. Укажите положительную сумму.",
                        "Банк не принимает платёж с отрицательной суммой.", "сумма"));

        AgentReply reply = turn("Переведи Дельте -500 рублей за товары");

        NEIGHBOURS.verify(postRequestedFor(urlPathEqualTo(Fakes.INTENTS))
                .withRequestBody(equalToJson("{\"amount\":\"-500.00\",\"counterpartyId\":\"CP-004\"}", true, true)));
        TurnStep prepare = reply.steps().get(1);
        assertThat(prepare.status()).isEqualTo(StepStatus.FAILED);
        assertThat(prepare.error().code()).isEqualTo("PAYMENT_AMOUNT_INVALID");
        assertThat(prepare.error().message()).isEqualTo("Сумма платежа должна быть больше нуля.");
        assertThat(prepare.error().retryable()).isFalse();
        assertThat(llm.requests().get(1).messages().getLast().content())
                .contains("\"code\":\"PAYMENT_AMOUNT_INVALID\"").contains("\"data\":null");
        assertThat(reply.status()).isEqualTo(TurnStatus.NEEDS_CLARIFICATION);
        assertThat(reply.missing()).containsExactly("сумма");
        assertThat(reply.actions()).isEmpty();
    }

    @Test
    void refusesAmountWhoseMinusSignTheModelDropped() throws Exception {
        LlmScript llm = llmScript()
                .thenCalls(LlmScript.call("call-1", "prepare_payment",
                        Map.of("counterpartyId", "CP-001", "amount", "500.00", "purpose", "За товары")))
                .thenAnswers(LlmScript.clarification(
                        "Платёж не подготовлен: сумма отрицательная. Укажите положительную сумму.",
                        "Платёж на отрицательную сумму невозможен.", "сумма"));

        AgentReply reply = turn("Переведи Альфе -500 рублей за товары");

        NEIGHBOURS.verify(0, postRequestedFor(urlPathEqualTo(Fakes.INTENTS)));
        TurnStep prepare = reply.steps().get(1);
        assertThat(prepare.status()).isEqualTo(StepStatus.FAILED);
        assertThat(prepare.error().code()).isEqualTo("NEGATIVE_AMOUNT_REQUESTED");
        assertThat(prepare.error().message()).isEqualTo(
                "Пользователь указал отрицательную сумму -500.00. Это проверка ассистента, запрос в банк не "
                        + "отправлялся. Платёж на такую сумму невозможен: "
                        + "попросите указать положительную сумму.");
        assertThat(prepare.error().retryable()).isFalse();
        assertThat(llm.requests().get(1).messages().getLast().content())
                .contains("\"code\":\"NEGATIVE_AMOUNT_REQUESTED\"");
        assertThat(audit.payloads(AuditEventType.ERROR, ErrorPayload.class)).isEmpty();
        assertThat(reply.actions()).isEmpty();
    }

    @Test
    void refusesDroppedMinusSignOfAmountNamedInEarlierTurn() throws Exception {
        llmScript()
                .thenCalls(LlmScript.call("call-1", "prepare_payment",
                        Map.of("counterpartyId", "CP-001", "amount", "500.00", "payerAccount", "BY00ACCOUNT1")))
                .thenAnswers(LlmScript.answer("Укажите положительную сумму."));

        AgentReply reply = turn("С первого",
                new ConversationMessage(ConversationRole.USER, "Переведи Альфе -500 рублей за товары", null, TestClock.START),
                new ConversationMessage(ConversationRole.AGENT, "С какого счёта списать?", null, TestClock.START));

        NEIGHBOURS.verify(0, postRequestedFor(urlPathEqualTo(Fakes.INTENTS)));
        assertThat(reply.steps().get(1).error().code()).isEqualTo("NEGATIVE_AMOUNT_REQUESTED");
        assertThat(reply.actions()).isEmpty();
    }

    @Test
    void tellsModelThatSeveralPayerAccountsAreChosenByTheUser() throws Exception {
        LlmScript llm = llmScript().thenAnswers(LlmScript.answer("Чем помочь?"));

        turn("Привет");

        Object payerAccount = llm.requests().getFirst().tools().stream()
                .filter(tool -> tool.name().equals("prepare_payment"))
                .map(tool -> ((Map<?, ?>) tool.parameters().get("properties")).get("payerAccount"))
                .findFirst().orElseThrow();
        assertThat(((Map<?, ?>) payerAccount).get("description").toString())
                .contains("единственный счёт клиента")
                .contains("при нескольких счетах инструмент вернёт варианты");
    }

    @Test
    void preparesAmountTheUserCorrectedToPositive() throws Exception {
        fakes.answers(post(urlPathEqualTo(Fakes.INTENTS)), TestData.awaitingIntent("intent-1", chatId));
        llmScript()
                .thenCalls(LlmScript.call("call-1", "prepare_payment",
                        Map.of("counterpartyId", "CP-001", "amount", "500.00", "purpose", "За товары")))
                .thenAnswers(LlmScript.answer(DRAFT_PREPARED));

        AgentReply reply = turn("Ошибся, 500",
                new ConversationMessage(ConversationRole.USER, "Переведи Альфе -500 рублей за товары", null, TestClock.START),
                new ConversationMessage(ConversationRole.AGENT, "Укажите положительную сумму.", null, TestClock.START));

        NEIGHBOURS.verify(postRequestedFor(urlPathEqualTo(Fakes.INTENTS))
                .withRequestBody(equalToJson("{\"amount\":\"500.00\",\"counterpartyId\":\"CP-001\"}", true, true)));
        assertThat(reply.steps().get(1).status()).isEqualTo(StepStatus.SUCCEEDED);
    }

    @Test
    void yesWithPendingPaymentOpensOtpDialogAndSignsNothing() throws Exception {
        PaymentIntent intent = prepareDraft();
        fakes.pendingIntents(chatId, intent);
        LlmScript llm = llmScript()
                .thenCalls(LlmScript.call("call-1", "request_otp_dialog", Map.of()))
                .thenAnswers(LlmScript.answer("Введите код подтверждения в открывшемся окне."));

        AgentReply reply = turn("Да");

        assertThat(llm.requests().getFirst().context().pendingPayment().intentId()).isEqualTo("intent-1");
        assertThat(llm.requests().getFirst().context().pendingPayment().expiresAt()).isEqualTo(intent.expiresAt());
        assertThat(reply.actions()).hasSize(1);
        assertThat(reply.actions().getFirst().type()).isEqualTo(UiActionType.OPEN_OTP_DIALOG);
        assertThat(reply.actions().getFirst().paymentIntent()).isEqualTo(intent);
        assertThat(reply.text()).isEqualTo("Введите код подтверждения в открывшемся окне.");
        assertThat(reply.steps().get(1).summary()).contains("840.50 BYN").contains("ООО Альфа");
        NEIGHBOURS.verify(0, anyRequestedFor(urlMatching(".*/(confirm|signature).*")));
    }

    @Test
    void yesWithoutPendingPaymentOpensNothing() throws Exception {
        fakes.pendingIntents(chatId);
        llmScript()
                .thenCalls(LlmScript.call("call-1", "request_otp_dialog", Map.of()))
                .thenAnswers(LlmScript.answer("Сейчас нет платежа, который ждёт подтверждения."));

        AgentReply reply = turn("Да");

        assertThat(reply.steps().get(1).status()).isEqualTo(StepStatus.FAILED);
        assertThat(reply.steps().get(1).error().code()).isEqualTo("NO_PENDING_PAYMENT");
        assertThat(reply.actions()).isEmpty();
    }

    @Test
    void noCancelsPendingPayment() throws Exception {
        PaymentIntent intent = prepareDraft();
        PaymentIntent cancelled = TestData.intent(
                "intent-1", chatId, PaymentIntentStatus.CANCELLED, PaymentIntentCloseReason.USER_CANCELLED, null);
        fakes.pendingIntents(chatId, intent);
        fakes.answers(post(urlPathEqualTo(Fakes.cancelPath("intent-1"))), cancelled);
        llmScript()
                .thenCalls(LlmScript.call("call-1", "cancel_payment", Map.of()))
                .thenAnswers(LlmScript.answer("Платёж отменён: черновик в банке не подписан и исполнен не будет.", new LlmFact("Отменено", "call-1")));

        AgentReply reply = turn("Нет");

        NEIGHBOURS.verify(1, postRequestedFor(urlPathEqualTo(Fakes.cancelPath("intent-1"))));
        assertThat(reply.actions()).containsExactly(new UiAction(UiActionType.UPDATE_PAYMENT_STATUS, cancelled));
        assertThat(reply.steps().get(1).summary()).startsWith("Платёж отменён: 840.50 BYN");
        assertThat(reply.facts()).hasSize(1);

        LlmScript next = llmScript().thenAnswers(LlmScript.answer("Чем ещё помочь?"));
        NEIGHBOURS.resetRequests();
        turn("Спасибо");
        assertThat(next.requests().getFirst().context().pendingPayment()).isNull();
    }

    @Test
    void passesTheStatedCurrencyAndTheTurnToPaymentProcessor() throws Exception {
        fakes.answers(post(urlPathEqualTo(Fakes.INTENTS)), TestData.awaitingIntent("intent-1", chatId));
        llmScript()
                .thenCalls(LlmScript.call("call-1", "prepare_payment",
                        Map.of("counterpartyId", "CP-001", "amount", "100.00", "purpose", "Оплата", "currency", " usd")))
                .thenAnswers(LlmScript.answer(DRAFT_PREPARED));

        AgentReply reply = turn("Переведи Альфе 100 долларов, оплата");

        NEIGHBOURS.verify(postRequestedFor(urlPathEqualTo(Fakes.INTENTS)).withRequestBody(equalToJson(
                "{\"currency\":\"USD\",\"turnId\":\"" + reply.turnId() + "\"}", true, true)));
    }

    @Test
    void currencyNoAccountIsInReachesTheModelAsTheReasonAndShowsNoCard() throws Exception {
        fakes.fails(post(urlPathEqualTo(Fakes.INTENTS)), 422, "PAYMENT_CURRENCY_UNAVAILABLE",
                "Платёж в EUR подготовить нельзя: у клиента нет счёта в EUR.", false,
                Map.of("currency", "EUR", "accountCurrencies", List.of("BYN")));
        LlmScript llm = llmScript()
                .thenCalls(LlmScript.call("call-1", "prepare_payment",
                        Map.of("counterpartyId", "CP-001", "amount", "100.00", "purpose", "Оплата", "currency", "EUR")))
                .thenAnswers(LlmScript.answer("Платёж в евро подготовить нельзя: у вас нет счёта в EUR."));

        AgentReply reply = turn("Переведи Альфе 100 евро, оплата");

        assertThat(reply.steps().get(1).error().code()).isEqualTo("PAYMENT_CURRENCY_UNAVAILABLE");
        assertThat(llm.requests().get(1).messages().getLast().content())
                .contains("PAYMENT_CURRENCY_UNAVAILABLE").contains("\"accountCurrencies\":[\"BYN\"]");
        assertThat(reply.actions()).isEmpty();
    }

    @Test
    void secondPaymentOfOneModelResponseIsRefusedAndOnlyTheFirstIsShown() throws Exception {
        PaymentIntent first = TestData.awaitingIntent("intent-1", chatId);
        fakes.answers(post(urlPathEqualTo(Fakes.INTENTS)), first);
        NEIGHBOURS.stubFor(post(urlPathEqualTo(Fakes.INTENTS))
                .withRequestBody(matchingJsonPath("$.counterpartyId", equalTo("CP-002")))
                .willReturn(Fakes.problem(409, "PAYMENT_ALREADY_PREPARED_IN_TURN",
                        "За один запрос готовится только один платёж.", false, Map.of("intentId", "intent-1"))));
        LlmScript llm = llmScript()
                .thenCalls(
                        LlmScript.call("call-1", "prepare_payment", Map.of("basedOnDocumentId", 9001)),
                        LlmScript.call("call-2", "prepare_payment",
                                Map.of("counterpartyId", "CP-002", "amount", "50.00", "purpose", "Оплата")))
                .thenAnswers(LlmScript.answer(DRAFT_PREPARED));

        AgentReply reply = turn("Повтори платёж Альфе и заплати Бете 50 рублей");

        TurnStep second = reply.steps().get(2);
        assertThat(second.status()).isEqualTo(StepStatus.FAILED);
        assertThat(second.error().code()).isEqualTo("PAYMENT_ALREADY_PREPARED_IN_TURN");
        assertThat(second.error().message()).contains("уже подготовлен").contains("отдельным сообщением");
        assertThat(llm.requests().get(1).messages().getLast().content()).contains("PAYMENT_ALREADY_PREPARED_IN_TURN");
        assertThat(reply.actions()).containsExactly(new UiAction(UiActionType.SHOW_PAYMENT_CONFIRMATION, first));
        NEIGHBOURS.verify(2, postRequestedFor(urlPathEqualTo(Fakes.INTENTS))
                .withRequestBody(matchingJsonPath("$.turnId", equalTo(reply.turnId()))));
    }

    /** A repeated request of the turn gets the intent as it is now: a closed one is neither called waiting nor shown. */
    @Test
    void intentOfTheTurnClosedMeanwhileIsReportedAsItIs() throws Exception {
        PaymentIntent cancelled = TestData.intent(
                "intent-1", chatId, PaymentIntentStatus.CANCELLED, PaymentIntentCloseReason.USER_CANCELLED, null);
        fakes.answers(post(urlPathEqualTo(Fakes.INTENTS)), cancelled);
        llmScript()
                .thenCalls(LlmScript.call("call-1", "prepare_payment", Map.of("basedOnDocumentId", 9001)))
                .thenAnswers(LlmScript.answer("Этот платёж уже отменён."));

        AgentReply reply = turn("Повтори платёж 9001");

        assertThat(reply.steps().get(1).summary())
                .doesNotContain("Ждёт подтверждения")
                .contains("уже не ждёт подтверждения").contains("отменён");
        assertThat(reply.actions()).containsExactly(new UiAction(UiActionType.UPDATE_PAYMENT_STATUS, cancelled));
        assertThat(reply.text()).isEqualTo("Этот платёж уже отменён.");
    }

    @Test
    void newDraftReplacesTheWaitingOneAndSaysSo() throws Exception {
        PaymentIntent previous = prepareDraft();
        PaymentIntent superseded = TestData.intent(
                "intent-1", chatId, PaymentIntentStatus.CANCELLED, PaymentIntentCloseReason.SUPERSEDED, null);
        PaymentIntent next = TestData.awaitingIntent("intent-2", chatId);
        fakes.pendingIntents(chatId, previous);
        fakes.intentsInStatus(chatId, PaymentIntentStatus.CANCELLED, superseded);
        fakes.answers(post(urlPathEqualTo(Fakes.INTENTS)), next);
        llmScript()
                .thenCalls(LlmScript.call("call-1", "prepare_payment",
                        Map.of("counterpartyId", "CP-001", "amount", "100.00", "purpose", "Оплата")))
                .thenAnswers(LlmScript.answer(DRAFT_PREPARED));

        AgentReply reply = turn("Теперь переведи Альфе 100 рублей, оплата");

        assertThat(reply.actions()).containsExactly(
                new UiAction(UiActionType.UPDATE_PAYMENT_STATUS, superseded),
                new UiAction(UiActionType.SHOW_PAYMENT_CONFIRMATION, next));
        assertThat(reply.text()).isEqualTo(DRAFT_PREPARED
                + " Прежний черновик платежа (840.50 BYN, получатель ООО Альфа) заменён новым и больше не действует.");
        assertThat(reply.steps().get(1).summary()).contains("заменён");
    }

    @Test
    void paymentFoundExpiredInsteadOfPendingUpdatesItsCard() throws Exception {
        PaymentIntent expired = TestData.intent(
                "intent-1", chatId, PaymentIntentStatus.EXPIRED, PaymentIntentCloseReason.CONFIRMATION_TIMEOUT, null);
        fakes.pendingIntents(chatId, expired);
        fakes.intentsInStatus(chatId, PaymentIntentStatus.AWAITING_CONFIRMATION);
        llmScript()
                .thenCalls(LlmScript.call("call-1", "get_pending_payment", Map.of()))
                .thenAnswers(LlmScript.answer("Срок подтверждения платежа истёк, он не отправлен."));

        AgentReply reply = turn("Что с моим платежом?");

        assertThat(reply.actions()).containsExactly(new UiAction(UiActionType.UPDATE_PAYMENT_STATUS, expired));
    }

    /** A previous turn of the chat that left a payment awaiting confirmation. */
    private PaymentIntent prepareDraft() throws Exception {
        PaymentIntent intent = TestData.awaitingIntent("intent-1", chatId);
        fakes.answers(post(urlPathEqualTo(Fakes.INTENTS)), intent);
        llmScript()
                .thenCalls(LlmScript.call("call-0", "prepare_payment", Map.of("basedOnDocumentId", 9001)))
                .thenAnswers(LlmScript.answer(DRAFT_PREPARED));
        turn("Повтори платёж 9001");
        NEIGHBOURS.resetAll();
        fakes.glossaryFinds();
        return intent;
    }
}
