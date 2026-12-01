package by.bankagent.facade.chat;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import by.bankagent.contracts.agent.ConversationMessage;
import by.bankagent.contracts.agent.ConversationRole;
import by.bankagent.contracts.audit.MessageChannel;
import by.bankagent.facade.support.FacadeIntegrationTest;
import by.bankagent.facade.support.Fixtures;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;

class ChatContextTest extends FacadeIntegrationTest {

    private static final int CONTEXT_SIZE = 50;

    @Autowired
    private StringRedisTemplate redis;

    @Autowired
    private ChatTranscript transcript;

    @Test
    void restoresTheContextFromTheDatabaseAfterRedisWasCleared() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        agentAnswersTurnWith(Fixtures.answer("turn-1", "Остаток 24950.00 BYN."));
        sendMessage(authorization, chatId, "Какой у меня остаток?");
        sendMessage(authorization, chatId, "А на втором счёте?");
        assertThat(redis.hasKey(contextKey(chatId))).isTrue();

        redis.getRequiredConnectionFactory().getConnection().serverCommands().flushAll();
        AGENT.resetRequests();
        sendMessage(authorization, chatId, "Хватит ли на аренду?");

        AGENT.verify(postRequestedFor(urlEqualTo(TURNS))
                .withRequestBody(matchingJsonPath("$.history.length()", equalTo("4")))
                .withRequestBody(matchingJsonPath("$.history[0].text", equalTo("Какой у меня остаток?")))
                .withRequestBody(matchingJsonPath("$.history[1].turnId", equalTo("turn-1")))
                .withRequestBody(matchingJsonPath("$.history[2].text", equalTo("А на втором счёте?")))
                .withRequestBody(matchingJsonPath("$.history[3].role", equalTo("AGENT"))));
        assertThat(redis.opsForList().size(contextKey(chatId))).isEqualTo(6);
    }

    @Test
    void cachesTheContextForADayAndExtendsItWithEveryMessage() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        agentAnswersTurnWith(Fixtures.answer("turn-1", "Остаток 24950.00 BYN."));
        sendMessage(authorization, chatId, "Какой у меня остаток?");
        sendMessage(authorization, chatId, "А на втором счёте?");

        List<String> cached = redis.opsForList().range(contextKey(chatId), 0, -1);

        assertThat(cached).hasSize(4);
        ConversationMessage first = json.readValue(cached.get(0), ConversationMessage.class);
        assertThat(first.role()).isEqualTo(ConversationRole.USER);
        assertThat(first.text()).isEqualTo("Какой у меня остаток?");
        assertThat(json.readValue(cached.get(3), ConversationMessage.class).turnId()).isEqualTo("turn-1");
        assertThat(redis.getExpire(contextKey(chatId), TimeUnit.SECONDS))
                .isBetween(Duration.ofHours(24).minusMinutes(1).toSeconds(), Duration.ofHours(24).toSeconds());
    }

    @Test
    void keepsOnlyTheLatestMessagesInTheContext() {
        UUID chatId = UUID.fromString(createChatDirectly());
        Instant start = Instant.parse("2031-05-10T09:00:00Z");
        for (int number = 1; number <= CONTEXT_SIZE + 5; number++) {
            transcript.append(ChatMessage.fromUser(
                    chatId, "сообщение " + number, MessageChannel.TEXT, start.plusSeconds(number)));
        }

        List<ConversationMessage> fromDatabase = transcript.recentContext(chatId);
        transcript.append(ChatMessage.fromUser(chatId, "ещё одно", MessageChannel.TEXT, start.plusSeconds(100)));
        List<ConversationMessage> fromCache = transcript.recentContext(chatId);

        assertThat(fromDatabase).hasSize(CONTEXT_SIZE);
        assertThat(fromDatabase.get(0).text()).isEqualTo("сообщение 6");
        assertThat(fromDatabase.get(CONTEXT_SIZE - 1).text()).isEqualTo("сообщение 55");
        assertThat(fromCache).hasSize(CONTEXT_SIZE);
        assertThat(fromCache.get(0).text()).isEqualTo("сообщение 7");
        assertThat(fromCache.get(CONTEXT_SIZE - 1).text()).isEqualTo("ещё одно");
        assertThat(redis.opsForList().size(contextKey(chatId.toString()))).isEqualTo(CONTEXT_SIZE);
    }

    @Test
    void rebuildsTheContextWhenTheCachedOneIsUnreadable() {
        UUID chatId = UUID.fromString(createChatDirectly());
        transcript.append(ChatMessage.fromUser(
                chatId, "настоящее сообщение", MessageChannel.TEXT, Instant.parse("2031-05-10T09:00:00Z")));
        redis.opsForList().rightPush(contextKey(chatId.toString()), "{not json");

        List<ConversationMessage> context = transcript.recentContext(chatId);

        assertThat(context).extracting(ConversationMessage::text).containsExactly("настоящее сообщение");
        assertThat(redis.opsForList().range(contextKey(chatId.toString()), 0, -1)).hasSize(1).noneMatch("{not json"::equals);
    }

    private String createChatDirectly() {
        try {
            return createChat(signIn(Fixtures.CLIENT_ID));
        } catch (Exception failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static String contextKey(String chatId) {
        return "chat:" + chatId + ":context";
    }
}
