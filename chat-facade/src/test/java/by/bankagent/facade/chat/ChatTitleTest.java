package by.bankagent.facade.chat;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matching;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import by.bankagent.contracts.llm.ChatTitleResponse;
import by.bankagent.contracts.llm.LlmUsage;
import by.bankagent.facade.support.FacadeIntegrationTest;
import by.bankagent.facade.support.Fixtures;
import by.bankagent.facade.support.TestEnvironment;
import com.github.tomakehurst.wiremock.matching.RequestPatternBuilder;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;

class ChatTitleTest extends FacadeIntegrationTest {

    private static final String CHAT_TITLE = "/v1/chat-title";
    private static final String ANSWER = "Последний платёж ООО Альфа - 12 ноября.";
    private static final String MODEL_TITLE = "Последний платёж ООО Альфа";
    private static final Duration WAIT = Duration.ofSeconds(5);
    private static final Duration QUIET_PERIOD = Duration.ofMillis(400);
    private static final Duration POLL_INTERVAL = Duration.ofMillis(50);
    private static final int MAX_USER_TEXT = 2000;
    private static final int MAX_AGENT_TEXT = 4000;
    private static final AtomicInteger QUESTION_NUMBER = new AtomicInteger();

    @Test
    void firstMessageSetsFirstMessageTitle() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        String question = newQuestion();
        agentAnswersTurnWith(Fixtures.answer("turn-1", ANSWER));
        modelFails();

        sendMessage(authorization, chatId, "  " + question.replace(" ", "   ") + "  ");

        assertThat(titleOf(authorization, chatId)).isEqualTo(question);
        assertThat(titleSourceOf(chatId)).isEqualTo("FIRST_MESSAGE");
    }

    @Test
    void firstMessageTitleDoesNotContainAnAccountNumber() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        agentAnswersTurnWith(Fixtures.answer("turn-1", ANSWER));
        modelFails();

        sendMessage(authorization, chatId, "Оплати счёт BY20 BPSB 3012 0000 0000 0000 0000");

        assertThat(titleOf(authorization, chatId)).isEqualTo("Оплати счёт");
    }

    @Test
    void modelTitleReplacesFirstMessageTitleAfterFirstTurn() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        String question = newQuestion();
        agentAnswersTurnWith(Fixtures.answer("turn-1", ANSWER));
        modelAnswers();

        sendMessage(authorization, chatId, question);

        awaitTitle(authorization, chatId, MODEL_TITLE);
        assertThat(titleSourceOf(chatId)).isEqualTo("MODEL");
        LLM_TITLES.verify(requestsFor(question).withRequestBody(matchingJsonPath("$.agentText", equalTo(ANSWER))));
    }

    @Test
    void cutsLongTextsToTheLimitsOfTheTitleEndpoint() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        String question = newQuestion() + " " + "слово ".repeat(500);
        agentAnswersTurnWith(Fixtures.answer("turn-1", "ответ ".repeat(900)));
        LLM_TITLES.stubFor(post(urlEqualTo(CHAT_TITLE))
                .withRequestBody(matchingJsonPath("$.userText", matching(".{1," + MAX_USER_TEXT + "}")))
                .withRequestBody(matchingJsonPath("$.agentText", matching("(?s).{1," + MAX_AGENT_TEXT + "}")))
                .willReturn(okJson(titleResponse())));

        sendMessage(authorization, chatId, question);

        assertThat(question.length()).isGreaterThan(MAX_USER_TEXT);
        awaitTitle(authorization, chatId, MODEL_TITLE);
        assertThat(titleSourceOf(chatId)).isEqualTo("MODEL");
    }

    @Test
    void failedModelKeepsFirstMessageTitle() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String failedChat = createChat(authorization);
        String slowChat = createChat(authorization);
        String failedQuestion = newQuestion();
        String slowQuestion = newQuestion();
        agentAnswersTurnWith(Fixtures.answer("turn-1", ANSWER));
        modelFails();
        LLM_TITLES.stubFor(post(urlEqualTo(CHAT_TITLE))
                .withRequestBody(matchingJsonPath("$.userText", equalTo(slowQuestion)))
                .willReturn(okJson(titleResponse()).withFixedDelay(TestEnvironment.TITLE_READ_TIMEOUT_MS * 3)));

        sendMessage(authorization, failedChat, failedQuestion);
        sendMessage(authorization, slowChat, slowQuestion);
        await(() -> modelRequests(failedQuestion) == 1 && modelRequests(slowQuestion) == 1);

        assertTitleStays(authorization, failedChat, failedQuestion);
        assertTitleStays(authorization, slowChat, slowQuestion);
        assertThat(titleSourceOf(failedChat)).isEqualTo("FIRST_MESSAGE");
        assertThat(titleSourceOf(slowChat)).isEqualTo("FIRST_MESSAGE");
    }

    @Test
    void userTitleIsNeverReplaced() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChatTitled(authorization, "Аренда за ноябрь");
        String question = newQuestion();
        agentAnswersTurnWith(Fixtures.answer("turn-1", ANSWER));
        modelAnswers();

        sendMessage(authorization, chatId, question);

        assertStaysTrue(() -> modelRequests(question) == 0
                && "Аренда за ноябрь".equals(titleOf(authorization, chatId)));
        assertThat(titleSourceOf(chatId)).isEqualTo("USER");
    }

    @Test
    void modelAnswerArrivingAfterTheUserRenamedTheChatKeepsTheUserTitle() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        String question = newQuestion();
        agentAnswersTurnWith(Fixtures.answer("turn-1", ANSWER));
        LLM_TITLES.stubFor(post(urlEqualTo(CHAT_TITLE)).willReturn(okJson(titleResponse()).withFixedDelay(400)));

        sendMessage(authorization, chatId, question);
        jdbc.sql("update chat set title = 'Моё имя', title_source = 'USER' where chat_id = :id")
                .param("id", UUID.fromString(chatId)).update();

        await(() -> modelRequests(question) == 1);
        assertStaysTrue(() -> "Моё имя".equals(titleOf(authorization, chatId)));
        assertThat(titleSourceOf(chatId)).isEqualTo("USER");
    }

    @Test
    void modelIsAskedOncePerChat() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        String question = newQuestion();
        agentAnswersTurnWith(Fixtures.answer("turn-1", ANSWER));
        modelAnswers();

        sendMessage(authorization, chatId, question);
        awaitTitle(authorization, chatId, MODEL_TITLE);
        sendMessage(authorization, chatId, "Почему ты так решил?");

        assertStaysTrue(() -> modelRequests(question) == 1 && modelRequests("Почему ты так решил?") == 0);
    }

    @Test
    void doubleSendAsksTheModelOnce() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        String question = newQuestion();
        agentAnswersTurnWith(Fixtures.answer("turn-1", ANSWER));
        modelAnswers();

        List<CompletableFuture<Void>> sends = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            sends.add(CompletableFuture.runAsync(() -> {
                try {
                    sendMessage(authorization, chatId, question);
                } catch (Exception failure) {
                    throw new IllegalStateException(failure);
                }
            }));
        }
        for (CompletableFuture<Void> send : sends) {
            send.get(10, TimeUnit.SECONDS);
        }
        awaitTitle(authorization, chatId, MODEL_TITLE);

        assertStaysTrue(() -> modelRequests(question) == 1);
    }

    @Test
    void failedTurnDoesNotAskModel() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        String question = newQuestion();
        agentFailsTurn();
        modelAnswers();

        sendMessage(authorization, chatId, question);

        assertStaysTrue(() -> modelRequests(question) == 0 && question.equals(titleOf(authorization, chatId)));
    }

    @Test
    void summarizesTheFirstMessageWhenItsOwnTurnFailed() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        String firstQuestion = newQuestion();
        String secondQuestion = newQuestion();
        agentFailsTurn();
        modelAnswers();
        sendMessage(authorization, chatId, firstQuestion);
        agentAnswersTurnWith(Fixtures.answer("turn-2", ANSWER));

        sendMessage(authorization, chatId, secondQuestion);

        awaitTitle(authorization, chatId, MODEL_TITLE);
        assertThat(modelRequests(firstQuestion)).isEqualTo(1);
        assertThat(modelRequests(secondQuestion)).isZero();
    }

    private static String newQuestion() {
        return "Когда я последний раз платил ООО Альфа? №" + QUESTION_NUMBER.incrementAndGet();
    }

    private String titleResponse() {
        return json.writeValueAsString(
                new ChatTitleResponse(MODEL_TITLE, new LlmUsage("default", "m", "chat_title_v1", 1, 1, 1)));
    }

    private void modelAnswers() {
        LLM_TITLES.stubFor(post(urlEqualTo(CHAT_TITLE)).willReturn(okJson(titleResponse())));
    }

    private void modelFails() {
        LLM_TITLES.stubFor(post(urlEqualTo(CHAT_TITLE))
                .willReturn(problem(503, "LLM_UNAVAILABLE", "Модель недоступна.", true)));
    }

    private void agentFailsTurn() {
        AGENT.stubFor(post(urlEqualTo(TURNS)).willReturn(problem(503, "LLM_UNAVAILABLE", "Модель недоступна.", true)));
    }

    private String createChatTitled(String authorization, String title) throws Exception {
        return body(mvc.perform(MockMvcRequestBuilders.post("/api/v1/chats")
                        .header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("title", title))))
                .andExpect(status().isCreated()).andReturn()).get("chatId").asString();
    }

    private String titleOf(String authorization, String chatId) throws Exception {
        JsonNode list = body(mvc.perform(get("/api/v1/chats").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk()).andReturn());
        for (JsonNode chat : list.get("items")) {
            if (chat.get("chatId").asString().equals(chatId)) {
                return chat.get("title").asString();
            }
        }
        throw new AssertionError("Chat " + chatId + " is not listed");
    }

    private String titleSourceOf(String chatId) {
        return jdbc.sql("select title_source from chat where chat_id = :id")
                .param("id", UUID.fromString(chatId)).query(String.class).single();
    }

    private static RequestPatternBuilder requestsFor(String userText) {
        return postRequestedFor(urlEqualTo(CHAT_TITLE)).withRequestBody(matchingJsonPath("$.userText", equalTo(userText)));
    }

    /** Requests to the title endpoint about the chat that started with this text. */
    private int modelRequests(String userText) {
        return LLM_TITLES.countRequestsMatching(requestsFor(userText).build()).getCount();
    }

    private void awaitTitle(String authorization, String chatId, String expected) throws Exception {
        await(() -> expected.equals(titleOf(authorization, chatId)));
    }

    private void assertTitleStays(String authorization, String chatId, String expected) throws Exception {
        assertStaysTrue(() -> expected.equals(titleOf(authorization, chatId)));
    }

    /** Polls until the condition holds; fails after {@link #WAIT}. */
    private static void await(Check condition) throws Exception {
        long deadline = System.nanoTime() + WAIT.toNanos();
        while (!condition.holds()) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("Condition was not met in " + WAIT);
            }
            pause();
        }
    }

    /** Polls for {@link #QUIET_PERIOD} and fails the moment the condition does not hold: for "nothing happens". */
    private static void assertStaysTrue(Check condition) throws Exception {
        long end = System.nanoTime() + QUIET_PERIOD.toNanos();
        do {
            assertThat(condition.holds()).as("condition holds during the quiet period").isTrue();
            pause();
        } while (System.nanoTime() < end);
    }

    private static void pause() {
        try {
            Thread.sleep(POLL_INTERVAL.toMillis());
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(interrupted);
        }
    }

    @FunctionalInterface
    private interface Check {
        boolean holds() throws Exception;
    }
}
