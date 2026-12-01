package by.bankagent.facade.conversation;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import by.bankagent.contracts.agent.TurnStatus;
import by.bankagent.contracts.audit.AgentReplyPayload;
import by.bankagent.contracts.audit.AuditEvent;
import by.bankagent.contracts.audit.AuditEventType;
import by.bankagent.contracts.audit.MessageChannel;
import by.bankagent.contracts.audit.UserMessagePayload;
import by.bankagent.facade.support.FacadeIntegrationTest;
import by.bankagent.facade.support.Fixtures;
import by.bankagent.facade.support.TestEnvironment;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.http.Fault;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

class ConversationApiTest extends FacadeIntegrationTest {

    private static final String QUESTION = "Когда я последний раз платил ООО Альфа?";
    private static final String ANSWER = "Последний платёж ООО Альфа - 12 ноября на 1250.00 BYN.";

    @Test
    void storesTheMessageAsksTheAgentAndReturnsItsStructuredAnswer() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        agentAnswersTurnWith(Fixtures.answer("turn-1", ANSWER));

        JsonNode exchange = sendMessage(authorization, chatId, QUESTION);

        assertConformsTo("MessageExchange", exchange);
        assertThat(exchange.get("eventMessages")).isEmpty();
        JsonNode userMessage = exchange.get("userMessage");
        assertThat(userMessage.get("role").asString()).isEqualTo("USER");
        assertThat(userMessage.get("channel").asString()).isEqualTo("TEXT");
        assertThat(userMessage.get("text").asString()).isEqualTo(QUESTION);
        assertThat(userMessage.get("chatId").asString()).isEqualTo(chatId);
        assertThat(userMessage.get("status").isNull()).isTrue();
        JsonNode agentMessage = exchange.get("agentMessage");
        assertThat(agentMessage.get("role").asString()).isEqualTo("AGENT");
        assertThat(agentMessage.get("channel").isNull()).isTrue();
        assertThat(agentMessage.get("status").asString()).isEqualTo("COMPLETED");
        assertThat(agentMessage.get("text").asString()).isEqualTo(ANSWER);
        assertThat(agentMessage.get("turnId").asString()).isEqualTo("turn-1");
        assertThat(agentMessage.get("modelProfile").asString()).isEqualTo("default");
        assertThat(agentMessage.get("error").isNull()).isTrue();
        assertThat(agentMessage.get("facts").get(0).get("stepId").asString()).isEqualTo("step-turn-1");
        assertThat(agentMessage.get("facts").get(0).get("sources").get(0).get("reference").asString())
                .isEqualTo("IFT0000020095192");
        assertThat(agentMessage.get("assumptions").get(0).get("basis").asString()).isEqualTo("В запросе нет даты");
        assertThat(agentMessage.get("gaps").get(0).get("impact").asString()).isEqualTo("Они не учтены");
        assertThat(agentMessage.get("steps").get(0).get("tool").asString()).isEqualTo("find_payments");
        assertThat(agentMessage.get("steps").get(0).get("arguments").get("counterparty").asString())
                .isEqualTo("ООО Альфа");
    }

    @Test
    void callsTheAgentOnBehalfOfTheClientOfTheSession() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        agentAnswersTurnWith(Fixtures.answer("turn-1", ANSWER));

        mvc.perform(post("/api/v1/chats/{chatId}/messages", chatId)
                        .header(HttpHeaders.AUTHORIZATION, authorization)
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "en")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("text", QUESTION, "modelProfile", "qwen"))))
                .andExpect(status().isOk());

        AGENT.verify(postRequestedFor(urlEqualTo(TURNS))
                .withHeader("X-Client-Id", equalTo(Long.toString(Fixtures.CLIENT_ID)))
                .withHeader("X-User-Id", equalTo(Long.toString(Fixtures.DEMO_USER_ID)))
                .withHeader("X-Chat-Id", equalTo(chatId))
                .withHeader("Accept-Language", equalTo("en"))
                .withRequestBody(equalToJson(json.writeValueAsString(Map.of(
                        "clientId", Fixtures.CLIENT_ID, "chatId", chatId, "text", QUESTION,
                        "modelProfile", "qwen", "history", List.of())))));
    }

    @Test
    void sendsPreviousMessagesToTheAgentAsHistoryOldestFirst() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        agentAnswersTurnWith(Fixtures.answer("turn-1", ANSWER));
        sendMessage(authorization, chatId, QUESTION);
        agentAnswersTurnWith(Fixtures.answer("turn-2", "Потому что это последний исполненный документ."));

        sendMessage(authorization, chatId, "Почему ты так решил?");

        AGENT.verify(postRequestedFor(urlEqualTo(TURNS))
                .withRequestBody(matchingJsonPath("$.text", equalTo("Почему ты так решил?")))
                .withRequestBody(matchingJsonPath("$.history.length()", equalTo("2")))
                .withRequestBody(matchingJsonPath("$.history[0].role", equalTo("USER")))
                .withRequestBody(matchingJsonPath("$.history[0].text", equalTo(QUESTION)))
                .withRequestBody(matchingJsonPath("$.history[1].role", equalTo("AGENT")))
                .withRequestBody(matchingJsonPath("$.history[1].text", equalTo(ANSWER)))
                .withRequestBody(matchingJsonPath("$.history[1].turnId", equalTo("turn-1"))));
    }

    @Test
    void keepsBothMessagesInTheHistoryOfTheChat() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        agentAnswersTurnWith(Fixtures.answer("turn-1", ANSWER));
        JsonNode exchange = sendMessage(authorization, chatId, QUESTION);

        JsonNode page = body(mvc.perform(get("/api/v1/chats/{chatId}/messages", chatId)
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk()).andReturn());

        assertConformsTo("MessagePage", page);
        assertThat(page.get("items")).hasSize(2);
        assertThat(page.get("items").get(0)).isEqualTo(exchange.get("userMessage"));
        assertThat(page.get("items").get(1)).isEqualTo(exchange.get("agentMessage"));
        assertThat(page.get("nextBefore").isNull()).isTrue();
    }

    @Test
    void savesProblemOfTheAgentAsFailedMessageInsteadOfLosingTheTurn() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        String detail = "Модель сейчас недоступна. Повторите запрос через минуту.";
        AGENT.stubFor(WireMock.post(urlEqualTo(TURNS)).willReturn(problem(503, "LLM_UNAVAILABLE", detail, true)));

        JsonNode exchange = sendMessage(authorization, chatId, QUESTION);

        assertConformsTo("MessageExchange", exchange);
        JsonNode agentMessage = exchange.get("agentMessage");
        assertThat(agentMessage.get("status").asString()).isEqualTo("FAILED");
        assertThat(agentMessage.get("text").asString()).isEqualTo(detail);
        assertThat(agentMessage.get("error").get("code").asString()).isEqualTo("LLM_UNAVAILABLE");
        assertThat(agentMessage.get("error").get("message").asString()).isEqualTo(detail);
        assertThat(agentMessage.get("error").get("retryable").asBoolean()).isTrue();
        assertThat(agentMessage.get("turnId").isNull()).isTrue();
        JsonNode page = body(mvc.perform(get("/api/v1/chats/{chatId}/messages", chatId)
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk()).andReturn());
        assertThat(page.get("items")).hasSize(2);
        assertThat(page.get("items").get(0).get("text").asString()).isEqualTo(QUESTION);
        assertThat(page.get("items").get(1)).isEqualTo(agentMessage);
    }

    @Test
    void savesTimeoutOfTheAgentAsFailedMessageWithAdviceToRetry() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        AGENT.stubFor(WireMock.post(urlEqualTo(TURNS)).willReturn(okJson(json.writeValueAsString(
                Fixtures.answer("turn-late", ANSWER))).withFixedDelay(TestEnvironment.AGENT_READ_TIMEOUT_MS * 2)));

        JsonNode agentMessage = sendMessage(authorization, chatId, QUESTION).get("agentMessage");

        assertThat(agentMessage.get("status").asString()).isEqualTo("FAILED");
        assertThat(agentMessage.get("error").get("code").asString()).isEqualTo("DEPENDENCY_TIMEOUT");
        assertThat(agentMessage.get("error").get("retryable").asBoolean()).isTrue();
        assertThat(agentMessage.get("text").asString())
                .isEqualTo("Внутренний сервис не ответил вовремя. Попробуйте повторить запрос через минуту.");
        assertThat(agentMessage.get("facts")).isEmpty();
    }

    @Test
    void savesBrokenConnectionAndUnreadableAnswerOfTheAgentAsFailedMessages() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);

        AGENT.stubFor(WireMock.post(urlEqualTo(TURNS)).willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));
        JsonNode afterReset = sendMessage(authorization, chatId, QUESTION).get("agentMessage");
        AGENT.stubFor(WireMock.post(urlEqualTo(TURNS)).willReturn(okJson("{\"turnId\": 17, \"status\": \"NO_SUCH\"}")));
        JsonNode afterGarbage = sendMessage(authorization, chatId, QUESTION).get("agentMessage");

        for (JsonNode agentMessage : List.of(afterReset, afterGarbage)) {
            assertThat(agentMessage.get("status").asString()).isEqualTo("FAILED");
            assertThat(agentMessage.get("error").get("code").asString()).isEqualTo("DEPENDENCY_UNAVAILABLE");
            assertThat(agentMessage.get("text").asString()).isEqualTo(
                    "Один из внутренних сервисов временно недоступен. Попробуйте повторить запрос через минуту.");
        }
    }

    @Test
    void describesFailureInEnglishWhenAsked() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        AGENT.stubFor(WireMock.post(urlEqualTo(TURNS)).willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));

        mvc.perform(messageRequest(authorization, chatId, QUESTION).header(HttpHeaders.ACCEPT_LANGUAGE, "en"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.agentMessage.error.message")
                        .value("An internal service is temporarily unavailable. Please try again in a minute."));
    }

    @Test
    void marksTurnTheAgentItselfReportedAsFailed() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);

        agentAnswersTurnWith(Fixtures.failedTurn("turn-1", "LLM_UNAVAILABLE", "Модель не ответила. Повторите запрос."));
        JsonNode retryable = sendMessage(authorization, chatId, QUESTION).get("agentMessage");
        agentAnswersTurnWith(Fixtures.failedTurn("turn-2", "LLM_INVALID_OUTPUT", "Модель ответила неразборчиво."));
        JsonNode notRetryable = sendMessage(authorization, chatId, QUESTION).get("agentMessage");
        agentAnswersTurnWith(Fixtures.failedTurn("turn-3", null, "Ход не удался."));
        JsonNode withoutCode = sendMessage(authorization, chatId, QUESTION).get("agentMessage");

        assertConformsTo("ChatMessage", retryable);
        assertThat(retryable.get("status").asString()).isEqualTo("FAILED");
        assertThat(retryable.get("turnId").asString()).isEqualTo("turn-1");
        assertThat(retryable.get("error")).isEqualTo(json.valueToTree(Map.of(
                "code", "LLM_UNAVAILABLE", "message", "Модель не ответила. Повторите запрос.", "retryable", true)));
        assertThat(notRetryable.get("error").get("code").asString()).isEqualTo("LLM_INVALID_OUTPUT");
        assertThat(notRetryable.get("error").get("retryable").asBoolean()).isFalse();
        assertThat(withoutCode.get("error").get("code").asString()).isEqualTo("INTERNAL_ERROR");
    }

    @Test
    void writesUserMessageAndAgentReplyToTheAuditJournal() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        agentAnswersTurnWith(Fixtures.answer("turn-1", ANSWER));

        JsonNode exchange = sendMessage(authorization, chatId, QUESTION);

        AuditEvent userEvent = audit.eventsOf(chatId, AuditEventType.USER_MESSAGE).get(0);
        assertThat(audit.eventsOf(chatId, AuditEventType.USER_MESSAGE)).hasSize(1);
        assertThat(userEvent.payload()).isEqualTo(new UserMessagePayload(
                exchange.get("userMessage").get("messageId").asString(), QUESTION, MessageChannel.TEXT));
        assertThat(userEvent.clientId()).isEqualTo(Fixtures.CLIENT_ID);
        assertThat(userEvent.userId()).isEqualTo(Fixtures.DEMO_USER_ID);
        assertThat(userEvent.service()).isEqualTo("chat-facade");
        assertThat(audit.eventsOf(chatId, AuditEventType.AGENT_REPLY)).hasSize(1);
        AuditEvent replyEvent = audit.eventsOf(chatId, AuditEventType.AGENT_REPLY).get(0);
        assertThat(replyEvent.turnId()).isEqualTo("turn-1");
        assertThat(replyEvent.payload()).isEqualTo(new AgentReplyPayload(
                exchange.get("agentMessage").get("messageId").asString(), TurnStatus.COMPLETED, ANSWER, 1, 1, 1, 1,
                List.of(), "default", null));
    }

    @Test
    void writesFailedTurnToTheAuditJournalWithItsErrorCode() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        AGENT.stubFor(WireMock.post(urlEqualTo(TURNS))
                .willReturn(problem(503, "LLM_UNAVAILABLE", "Модель сейчас недоступна.", true)));

        sendMessage(authorization, chatId, QUESTION);

        AgentReplyPayload payload =
                (AgentReplyPayload) audit.eventsOf(chatId, AuditEventType.AGENT_REPLY).get(0).payload();
        assertThat(payload.status()).isEqualTo(TurnStatus.FAILED);
        assertThat(payload.errorCode()).isEqualTo("LLM_UNAVAILABLE");
        assertThat(payload.stepCount()).isZero();
    }

    @Test
    void rejectsBlankAndOverlongTextWithoutAskingTheAgent() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        agentAnswersTurnWith(Fixtures.answer("turn-1", ANSWER));

        for (String text : List.of("", "   ", "я".repeat(4001))) {
            JsonNode problem = body(mvc.perform(messageRequest(authorization, chatId, text))
                    .andExpect(status().isUnprocessableContent()).andReturn());
            assertConformsTo("Problem", problem);
            assertThat(problem.get("code").asString()).isEqualTo("VALIDATION_FAILED");
            assertThat(problem.get("violations").get(0).get("field").asString()).isEqualTo("text");
        }
        assertThat(AGENT.getAllServeEvents()).isEmpty();
        mvc.perform(messageRequest(authorization, chatId, "я".repeat(4000))).andExpect(status().isOk());
    }

    @Test
    void refusesMessageToChatOfAnotherClientWithoutAskingTheAgent() throws Exception {
        String foreignChat = createChat(signIn(Fixtures.OTHER_CLIENT_ID));
        String authorization = signIn(Fixtures.CLIENT_ID);
        agentAnswersTurnWith(Fixtures.answer("turn-1", ANSWER));

        mvc.perform(messageRequest(authorization, foreignChat, QUESTION))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        assertThat(AGENT.getAllServeEvents()).isEmpty();
    }
}
