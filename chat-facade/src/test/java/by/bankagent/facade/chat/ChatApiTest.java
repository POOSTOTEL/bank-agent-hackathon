package by.bankagent.facade.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import by.bankagent.contracts.audit.MessageChannel;
import by.bankagent.facade.support.FacadeIntegrationTest;
import by.bankagent.facade.support.Fixtures;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

class ChatApiTest extends FacadeIntegrationTest {

    @Autowired
    private ChatTranscript transcript;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void createsChatWithDefaultTitleInTheLanguageOfTheRequest() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);

        JsonNode russian = body(mvc.perform(post("/api/v1/chats").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isCreated()).andReturn());
        JsonNode english = body(mvc.perform(post("/api/v1/chats")
                        .header(HttpHeaders.AUTHORIZATION, authorization)
                        .header(HttpHeaders.ACCEPT_LANGUAGE, "en")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\": \"  \"}"))
                .andExpect(status().isCreated()).andReturn());

        assertConformsTo("Chat", russian);
        assertThat(russian.get("title").asString()).isEqualTo("Новый чат");
        assertThat(russian.get("updatedAt")).isEqualTo(russian.get("createdAt"));
        assertThat(english.get("title").asString()).isEqualTo("New chat");
    }

    @Test
    void createsChatWithTheTitleFromTheRequest() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);

        mvc.perform(post("/api/v1/chats")
                        .header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\": \" Аренда за ноябрь \"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Аренда за ноябрь"));
    }

    @Test
    void rejectsTitleLongerThanTheContractAllows() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);

        mvc.perform(post("/api/v1/chats")
                        .header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\": \"" + "я".repeat(201) + "\"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.violations[0].field").value("title"));
        mvc.perform(post("/api/v1/chats")
                        .header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\": \"" + "я".repeat(200) + "\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    void listsOnlyChatsOfTheClientWithTheLatestUpdatedFirst() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String foreignChat = createChat(signIn(Fixtures.OTHER_CLIENT_ID));
        String older = createChat(authorization);
        String newer = createChat(authorization);
        transcript.append(ChatMessage.fromUser(UUID.fromString(older), "Какой у меня остаток?", MessageChannel.TEXT,
                Instant.parse("2031-01-15T10:00:00Z")));

        JsonNode chats = body(mvc.perform(get("/api/v1/chats").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk()).andReturn());

        assertConformsTo("ChatList", chats);
        List<String> ids = idsOf(chats.get("items"), "chatId");
        assertThat(ids).doesNotContain(foreignChat);
        assertThat(ids.indexOf(older)).isLessThan(ids.indexOf(newer)).isNotNegative();
        assertThat(chats.get("items").get(ids.indexOf(older)).get("updatedAt").asString())
                .isEqualTo("2031-01-15T10:00:00Z");
    }

    @Test
    void reportsChatOfAnotherClientAsMissing() throws Exception {
        String foreignChat = createChat(signIn(Fixtures.OTHER_CLIENT_ID));
        String authorization = signIn(Fixtures.CLIENT_ID);

        JsonNode problem = body(mvc.perform(get("/api/v1/chats/{chatId}/messages", foreignChat)
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isNotFound()).andReturn());

        assertConformsTo("Problem", problem);
        assertThat(problem.get("code").asString()).isEqualTo("NOT_FOUND");
        assertThat(problem.get("detail").asString()).isEqualTo("Запрошенный объект не найден.");
    }

    @Test
    void reportsUnknownAndMalformedChatIdAsMissing() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);

        for (String chatId : List.of(UUID.randomUUID().toString(), "not-a-uuid")) {
            mvc.perform(get("/api/v1/chats/{chatId}/messages", chatId).header(HttpHeaders.AUTHORIZATION, authorization))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        }
    }

    @Test
    void pagesHistoryAcrossTheBoundaryOfMonthlyPartitions() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        List<String> texts = List.of("ноябрь-1", "ноябрь-2", "ноябрь-3", "декабрь-1", "декабрь-2");
        List<Instant> moments = List.of(
                Instant.parse("2031-11-30T23:59:58Z"),
                Instant.parse("2031-11-30T23:59:59.999998Z"),
                Instant.parse("2031-11-30T23:59:59.999999Z"),
                Instant.parse("2031-12-01T00:00:00Z"),
                Instant.parse("2031-12-01T00:00:00.000001Z"));
        for (int index = 0; index < texts.size(); index++) {
            transcript.append(ChatMessage.fromUser(
                    UUID.fromString(chatId), texts.get(index), MessageChannel.TEXT, moments.get(index)));
        }

        List<String> read = new ArrayList<>();
        String before = null;
        int pages = 0;
        do {
            MockHttpServletRequestBuilder request = get("/api/v1/chats/{chatId}/messages", chatId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .param("limit", "2");
            if (before != null) {
                request.param("before", before);
            }
            JsonNode page = body(mvc.perform(request).andExpect(status().isOk()).andReturn());
            assertConformsTo("MessagePage", page);
            read.addAll(0, idsOf(page.get("items"), "text"));
            before = page.get("nextBefore").isNull() ? null : page.get("nextBefore").asString();
            pages++;
        } while (before != null);

        assertThat(read).containsExactlyElementsOf(texts);
        assertThat(pages).isEqualTo(3);
        assertThat(partitionsHolding(chatId)).containsExactly("chat_message_2031_11", "chat_message_2031_12");
    }

    @Test
    void keepsTheOrderOfMessagesWrittenAtTheSameInstant() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        Instant sameInstant = Instant.parse("2031-03-10T12:00:00Z");
        List<String> texts = List.of("первое", "второе", "третье", "четвёртое");
        for (String text : texts) {
            transcript.append(ChatMessage.fromUser(UUID.fromString(chatId), text, MessageChannel.TEXT, sameInstant));
        }

        JsonNode latest = body(mvc.perform(get("/api/v1/chats/{chatId}/messages", chatId)
                        .header(HttpHeaders.AUTHORIZATION, authorization).param("limit", "3"))
                .andExpect(status().isOk()).andReturn());
        JsonNode older = body(mvc.perform(get("/api/v1/chats/{chatId}/messages", chatId)
                        .header(HttpHeaders.AUTHORIZATION, authorization)
                        .param("before", latest.get("nextBefore").asString()))
                .andExpect(status().isOk()).andReturn());

        assertThat(idsOf(latest.get("items"), "text")).containsExactly("второе", "третье", "четвёртое");
        assertThat(idsOf(older.get("items"), "text")).containsExactly("первое");
        assertThat(older.get("nextBefore").isNull()).isTrue();
    }

    @Test
    void returnsLastPageWithoutCursorWhenItIsExactlyFull() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        transcript.append(ChatMessage.fromUser(UUID.fromString(chatId), "единственное", MessageChannel.TEXT,
                Instant.parse("2031-03-10T12:00:00Z")));

        mvc.perform(get("/api/v1/chats/{chatId}/messages", chatId)
                        .header(HttpHeaders.AUTHORIZATION, authorization).param("limit", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].role").value("USER"))
                .andExpect(jsonPath("$.items[0].channel").value("TEXT"))
                .andExpect(jsonPath("$.nextBefore").doesNotExist());
    }

    @Test
    void rejectsPageSizeOutsideTheContractAndForeignCursor() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);

        for (String limit : List.of("0", "101")) {
            mvc.perform(get("/api/v1/chats/{chatId}/messages", chatId)
                            .header(HttpHeaders.AUTHORIZATION, authorization).param("limit", limit))
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        }
        for (String limit : List.of("1", "100")) {
            mvc.perform(get("/api/v1/chats/{chatId}/messages", chatId)
                            .header(HttpHeaders.AUTHORIZATION, authorization).param("limit", limit))
                    .andExpect(status().isOk());
        }
        mvc.perform(get("/api/v1/chats/{chatId}/messages", chatId)
                        .header(HttpHeaders.AUTHORIZATION, authorization).param("before", "made-up"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.violations[0].field").value("before"))
                .andExpect(jsonPath("$.violations[0].message")
                        .value("Курсор не получен из предыдущей страницы истории."));
    }

    private List<String> partitionsHolding(String chatId) {
        return jdbc.sql("""
                        select distinct tableoid::regclass::text from chat_message
                         where chat_id = :chatId order by 1
                        """)
                .param("chatId", UUID.fromString(chatId))
                .query(String.class)
                .list();
    }

    private static List<String> idsOf(JsonNode items, String property) {
        List<String> values = new ArrayList<>();
        items.forEach(item -> values.add(item.get(property).asString()));
        return values;
    }
}
