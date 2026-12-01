package by.bankagent.facade.chat;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;

import by.bankagent.facade.support.FacadeIntegrationTest;
import by.bankagent.facade.support.Fixtures;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;

/** The facade with Redis switched off: its address points to a port nobody listens on. */
class RedisDownTest extends FacadeIntegrationTest {

    @DynamicPropertySource
    static void redisIsDown(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", () -> "127.0.0.1");
        registry.add("spring.data.redis.port", RedisDownTest::closedPort);
    }

    @Test
    void processesTurnsAndKeepsTheContextWithoutRedis() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        agentAnswersTurnWith(Fixtures.answer("turn-1", "Остаток 24950.00 BYN."));

        JsonNode first = sendMessage(authorization, chatId, "Какой у меня остаток?");
        JsonNode second = sendMessage(authorization, chatId, "А на втором счёте?");

        assertThat(first.get("agentMessage").get("status").asString()).isEqualTo("COMPLETED");
        assertThat(second.get("agentMessage").get("text").asString()).isEqualTo("Остаток 24950.00 BYN.");
        AGENT.verify(postRequestedFor(urlEqualTo(TURNS))
                .withRequestBody(matchingJsonPath("$.text", equalTo("А на втором счёте?")))
                .withRequestBody(matchingJsonPath("$.history.length()", equalTo("2")))
                .withRequestBody(matchingJsonPath("$.history[0].text", equalTo("Какой у меня остаток?")))
                .withRequestBody(matchingJsonPath("$.history[1].turnId", equalTo("turn-1"))));
        mvc.perform(get("/api/v1/chats/{chatId}/messages", chatId).header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(4));
    }

    @Test
    void staysHealthyWithoutRedis() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    private static int closedPort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException noFreePort) {
            throw new UncheckedIOException(noFreePort);
        }
    }
}
