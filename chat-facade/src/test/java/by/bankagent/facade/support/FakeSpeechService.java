package by.bankagent.facade.support;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Stand-in for {@code POST /v1/transcriptions} of {@code llm-service}. Unlike a recording mock server it
 * reads the upload as a stream and throws it away, so a test can send a large body and observe when the
 * first part of it arrives.
 */
public final class FakeSpeechService {

    private static final int BUFFER_SIZE = 64 * 1024;

    private final HttpServer server;
    private final AtomicLong receivedBytes = new AtomicLong();
    private final AtomicInteger calls = new AtomicInteger();

    private volatile int status;
    private volatile String body;
    private volatile String lastContentType;
    private volatile String lastQuery;
    private volatile String lastClientId;
    private volatile long signalAfterBytes;
    private volatile CountDownLatch signal;

    public FakeSpeechService() {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException unavailable) {
            throw new UncheckedIOException(unavailable);
        }
        server.createContext("/v1/transcriptions", this::handle);
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
        reset();
    }

    public String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    public void reset() {
        answerWith(200, "{\"text\": \"\", \"language\": \"ru\", \"model\": \"fake-whisper\"}");
        receivedBytes.set(0);
        calls.set(0);
        lastContentType = null;
        lastQuery = null;
        lastClientId = null;
        signal = null;
    }

    public void recognizeAs(String text) {
        answerWith(200, "{\"text\": \"" + text + "\", \"language\": \"ru\", \"model\": \"fake-whisper\"}");
    }

    public void answerWith(int responseStatus, String responseBody) {
        status = responseStatus;
        body = responseBody;
    }

    /** The returned latch opens as soon as the service has read that many bytes of an upload. */
    public CountDownLatch signalAfter(long bytes) {
        signalAfterBytes = bytes;
        signal = new CountDownLatch(1);
        return signal;
    }

    public long receivedBytes() {
        return receivedBytes.get();
    }

    public int calls() {
        return calls.get();
    }

    public String lastContentType() {
        return lastContentType;
    }

    public String lastQuery() {
        return lastQuery;
    }

    public String lastClientId() {
        return lastClientId;
    }

    private void handle(HttpExchange exchange) throws IOException {
        calls.incrementAndGet();
        lastContentType = exchange.getRequestHeaders().getFirst("Content-Type");
        lastQuery = exchange.getRequestURI().getQuery();
        lastClientId = exchange.getRequestHeaders().getFirst("X-Client-Id");
        drain(exchange.getRequestBody());
        byte[] response = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type",
                status < 400 ? "application/json" : "application/problem+json");
        exchange.sendResponseHeaders(status, response.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(response);
        }
    }

    private void drain(InputStream upload) throws IOException {
        byte[] buffer = new byte[BUFFER_SIZE];
        int read;
        while ((read = upload.read(buffer)) >= 0) {
            long total = receivedBytes.addAndGet(read);
            CountDownLatch waiting = signal;
            if (waiting != null && total >= signalAfterBytes) {
                waiting.countDown();
            }
        }
    }
}
