package by.bankagent.facade.conversation;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.io.InputStream;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import by.bankagent.contracts.audit.AuditEventType;
import by.bankagent.contracts.audit.MessageChannel;
import by.bankagent.contracts.audit.UserMessagePayload;
import by.bankagent.facade.support.FacadeIntegrationTest;
import by.bankagent.facade.support.Fixtures;
import by.bankagent.facade.support.TestEnvironment;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

class VoiceApiTest extends FacadeIntegrationTest {

    private static final String RECOGNIZED = "Сколько денег на счетах?";
    private static final String ANSWER = "На счетах 18.00 BYN.";
    private static final byte[] RECORDING = {26, 69, -33, -93, 1, 2, 3, 4};
    private static final int SOCKET_TIMEOUT_MS = 10_000;

    @LocalServerPort
    private int port;

    @Test
    void recognizesTheRecordingAndRunsTheUsualTurnWithIt() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        SPEECH.recognizeAs("  " + RECOGNIZED + " ");
        agentAnswersTurnWith(Fixtures.answer("turn-1", ANSWER));

        JsonNode exchange = body(mvc.perform(voiceRequest(authorization, chatId, RECORDING).queryParam("modelProfile", "qwen"))
                .andExpect(status().isOk()).andReturn());

        assertConformsTo("VoiceExchange", exchange);
        assertThat(exchange.get("transcript").asString()).isEqualTo(RECOGNIZED);
        assertThat(exchange.get("userMessage").get("text").asString()).isEqualTo(RECOGNIZED);
        assertThat(exchange.get("userMessage").get("channel").asString()).isEqualTo("VOICE");
        assertThat(exchange.get("agentMessage").get("text").asString()).isEqualTo(ANSWER);
        assertThat(SPEECH.receivedBytes()).isEqualTo(RECORDING.length);
        assertThat(SPEECH.lastContentType()).startsWith("audio/webm");
        assertThat(SPEECH.lastQuery()).isEqualTo("language=ru");
        assertThat(SPEECH.lastClientId()).isEqualTo(Long.toString(Fixtures.CLIENT_ID));
        AGENT.verify(postRequestedFor(urlEqualTo(TURNS))
                .withRequestBody(matchingJsonPath("$.text", equalTo(RECOGNIZED)))
                .withRequestBody(matchingJsonPath("$.modelProfile", equalTo("qwen"))));
        assertThat(audit.eventsOf(chatId, AuditEventType.USER_MESSAGE).get(0).payload()).isEqualTo(
                new UserMessagePayload(exchange.get("userMessage").get("messageId").asString(), RECOGNIZED,
                        MessageChannel.VOICE));
    }

    @Test
    void answersRecordingWithoutSpeechWithoutAskingTheAgentOrStoringAMessage() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        SPEECH.recognizeAs("   ");

        JsonNode problem = body(mvc.perform(voiceRequest(authorization, chatId, RECORDING))
                .andExpect(status().isUnprocessableContent()).andReturn());

        assertConformsTo("Problem", problem);
        assertThat(problem.get("code").asString()).isEqualTo("SPEECH_NOT_RECOGNIZED");
        assertThat(problem.get("detail").asString()).isEqualTo(
                "Не удалось разобрать речь в записи. Повторите запись ближе к микрофону или введите запрос текстом.");
        assertThat(AGENT.getAllServeEvents()).isEmpty();
        assertThat(audit.eventsOf(chatId, AuditEventType.USER_MESSAGE)).isEmpty();
    }

    @Test
    void answersEmptyRecordingWithoutCallingTheRecognizer() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);

        mvc.perform(voiceRequest(authorization, chatId, new byte[0]))
                .andExpect(status().isUnprocessableContent())
                .andExpect(result -> assertThat(body(result).get("code").asString()).isEqualTo("SPEECH_NOT_RECOGNIZED"));

        assertThat(SPEECH.calls()).isZero();
        assertThat(AGENT.getAllServeEvents()).isEmpty();
    }

    @Test
    void passesOnTheVerdictOfTheRecognizerAboutUnintelligibleSpeech() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        SPEECH.answerWith(422, json.writeValueAsString(Map.of("type", "about:blank", "title",
                "SPEECH_NOT_RECOGNIZED", "status", 422, "detail", "Речь не распознана.", "code",
                "SPEECH_NOT_RECOGNIZED", "retryable", false)));

        mvc.perform(voiceRequest(authorization, chatId, RECORDING))
                .andExpect(status().isUnprocessableContent())
                .andExpect(result -> assertThat(body(result).get("code").asString()).isEqualTo("SPEECH_NOT_RECOGNIZED"));

        assertThat(AGENT.getAllServeEvents()).isEmpty();
    }

    @Test
    void reportsUnreachableRecognizerAsUnavailableModel() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        SPEECH.answerWith(502, "<html>Bad Gateway</html>");

        JsonNode problem = body(mvc.perform(voiceRequest(authorization, chatId, RECORDING))
                .andExpect(status().isServiceUnavailable()).andReturn());

        assertConformsTo("Problem", problem);
        assertThat(problem.get("code").asString()).isEqualTo("LLM_UNAVAILABLE");
        assertThat(problem.get("detail").asString()).isEqualTo(
                "Сервис распознавания речи сейчас недоступен. Повторите попытку через минуту или введите запрос текстом.");
        assertThat(AGENT.getAllServeEvents()).isEmpty();
    }

    @Test
    void namesRecognitionAsUnavailableWhenTheRecognizerReportsItsProviderDown() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        SPEECH.answerWith(503, json.writeValueAsString(Map.of("type", "about:blank", "title", "Service Unavailable",
                "status", 503, "detail", "Модель сейчас недоступна. Попробуйте повторить запрос через минуту.",
                "code", "LLM_UNAVAILABLE", "retryable", true)));

        JsonNode problem = body(mvc.perform(voiceRequest(authorization, chatId, RECORDING))
                .andExpect(status().isServiceUnavailable()).andReturn());

        assertThat(problem.get("code").asString()).isEqualTo("LLM_UNAVAILABLE");
        assertThat(problem.get("detail").asString()).isEqualTo(
                "Сервис распознавания речи сейчас недоступен. Повторите попытку через минуту или введите запрос текстом.");
        assertThat(AGENT.getAllServeEvents()).isEmpty();
    }

    @Test
    void refusesRecordingDeclaredLargerThanTheLimitBeforeReadingIt() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);

        String response;
        // Only the headers are sent: the facade has to answer from the declared size alone.
        try (Socket socket = new Socket("127.0.0.1", port)) {
            socket.setSoTimeout(SOCKET_TIMEOUT_MS);
            String head = "POST /api/v1/chats/" + chatId + "/voice HTTP/1.1\r\nHost: 127.0.0.1\r\n"
                    + "Authorization: " + authorization + "\r\nContent-Type: audio/webm\r\n"
                    + "Content-Length: " + (TestEnvironment.MAX_AUDIO_BYTES + 1) + "\r\n\r\n";
            socket.getOutputStream().write(head.getBytes(StandardCharsets.US_ASCII));
            socket.getOutputStream().flush();
            response = readUntil(socket.getInputStream(), "AUDIO_TOO_LARGE");
        }

        assertThat(response).startsWith("HTTP/1.1 413").contains("AUDIO_TOO_LARGE");
        assertThat(SPEECH.calls()).isZero();
        assertThat(AGENT.getAllServeEvents()).isEmpty();
    }

    @Test
    void stopsForwardingChunkedRecordingThatGrowsPastTheLimit() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);

        HttpResponse<String> response = sendStreamed(authorization, chatId,
                new GeneratedAudio(TestEnvironment.MAX_AUDIO_BYTES + 1024 * 1024, Long.MAX_VALUE, new CountDownLatch(0)),
                -1);

        assertThat(response.statusCode()).isEqualTo(413);
        assertThat(json.readTree(response.body()).get("code").asString()).isEqualTo("AUDIO_TOO_LARGE");
        assertThat(SPEECH.receivedBytes()).isLessThanOrEqualTo(TestEnvironment.MAX_AUDIO_BYTES);
        assertThat(AGENT.getAllServeEvents()).isEmpty();
    }

    /**
     * The client holds back the rest of the recording until the recognizer has received its first part.
     * A facade that read the whole body before forwarding it would wait forever, and the client gives up.
     */
    @Test
    void forwardsTheRecordingToTheRecognizerWhileItIsStillBeingUploaded() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        String chatId = createChat(authorization);
        SPEECH.recognizeAs(RECOGNIZED);
        agentAnswersTurnWith(Fixtures.answer("turn-1", ANSWER));
        long firstPart = 1024 * 1024;
        long total = 32L * 1024 * 1024;
        // Less than the first part: buffers on the way may hold its tail until more data comes.
        CountDownLatch firstPartArrived = SPEECH.signalAfter(firstPart / 4);

        HttpResponse<String> response = sendStreamed(authorization, chatId,
                new GeneratedAudio(total, firstPart, firstPartArrived), total);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(json.readTree(response.body()).get("transcript").asString()).isEqualTo(RECOGNIZED);
        assertThat(SPEECH.receivedBytes()).isEqualTo(total);
    }

    private MockHttpServletRequestBuilder voiceRequest(String authorization, String chatId, byte[] recording) {
        return post("/api/v1/chats/{chatId}/voice", chatId)
                .header(HttpHeaders.AUTHORIZATION, authorization)
                .contentType("audio/webm")
                .content(recording);
    }

    /** What the server has sent until the marker appeared or it closed the connection. */
    private static String readUntil(InputStream response, String marker) throws IOException {
        StringBuilder received = new StringBuilder();
        byte[] buffer = new byte[1024];
        int read;
        while (!received.toString().contains(marker) && (read = response.read(buffer)) >= 0) {
            received.append(new String(buffer, 0, read, StandardCharsets.UTF_8));
        }
        return received.toString();
    }

    /**
     * @param contentLength declared size, or a negative number for a chunked upload
     */
    private HttpResponse<String> sendStreamed(String authorization, String chatId, InputStream audio, long contentLength)
            throws IOException, InterruptedException {
        HttpRequest.BodyPublisher streamed = HttpRequest.BodyPublishers.ofInputStream(() -> audio);
        HttpRequest request = HttpRequest.newBuilder(
                        URI.create("http://127.0.0.1:" + port + "/api/v1/chats/" + chatId + "/voice"))
                .header(HttpHeaders.AUTHORIZATION, authorization)
                .header(HttpHeaders.CONTENT_TYPE, "audio/webm")
                .timeout(Duration.ofSeconds(60))
                .POST(contentLength < 0 ? streamed : HttpRequest.BodyPublishers.fromPublisher(streamed, contentLength))
                .build();
        try (HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()) {
            return client.send(request, HttpResponse.BodyHandlers.ofString());
        }
    }

    /** A recording of the given size produced on the fly; after {@code pauseAt} bytes it waits for the gate. */
    private static final class GeneratedAudio extends InputStream {

        private static final long GATE_TIMEOUT_SECONDS = 20;

        private final long size;
        private final long pauseAt;
        private final CountDownLatch gate;
        private long produced;

        GeneratedAudio(long size, long pauseAt, CountDownLatch gate) {
            this.size = size;
            this.pauseAt = pauseAt;
            this.gate = gate;
        }

        @Override
        public int read() throws IOException {
            byte[] single = new byte[1];
            return read(single, 0, 1) < 0 ? -1 : single[0] & 0xFF;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            if (produced >= size) {
                return -1;
            }
            if (produced >= pauseAt) {
                awaitGate();
            }
            long limit = produced < pauseAt ? Math.min(pauseAt, size) : size;
            int count = (int) Math.min(length, limit - produced);
            Arrays.fill(buffer, offset, offset + count, (byte) (produced & 0x7F));
            produced += count;
            return count;
        }

        private void awaitGate() throws IOException {
            try {
                if (!gate.await(GATE_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                    throw new IOException("The recognizer got nothing while the upload was held back");
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IOException(interrupted);
            }
        }
    }
}
