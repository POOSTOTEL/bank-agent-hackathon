package by.bankagent.retrieval.support;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import by.bankagent.contracts.llm.EmbeddingsRequest;
import by.bankagent.contracts.llm.EmbeddingsResponse;
import by.bankagent.contracts.llm.LlmServiceApi;
import by.bankagent.contracts.llm.RerankRequest;
import by.bankagent.contracts.llm.RerankResponse;
import by.bankagent.contracts.llm.RerankResult;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import tools.jackson.databind.json.JsonMapper;

/**
 * A stand-in for {@code llm-service} that speaks its contract. Embeddings are bags of letter trigrams,
 * so texts that look alike get close vectors; a test can declare two texts to mean the same and set
 * the relevance the reranker reports for a document.
 */
public final class FakeLlmService {

    public static final int DIMENSIONS = 1024;

    private static final double DEFAULT_RELEVANCE = 0.05;
    private static final String PROBLEM_UNAVAILABLE = """
            {"type":"about:blank","title":"Service Unavailable","status":503,
             "detail":"Модель временно недоступна.","code":"LLM_UNAVAILABLE","retryable":true}
            """;

    private final JsonMapper json = JsonMapper.builder().build();
    private final HttpServer server;
    private final Map<String, String> sameMeaning = new ConcurrentHashMap<>();
    private final Map<String, Double> relevance = new ConcurrentHashMap<>();
    private final List<List<String>> embeddedTexts = new CopyOnWriteArrayList<>();
    private final List<RerankRequest> rerankRequests = new CopyOnWriteArrayList<>();
    private volatile boolean embeddingsAvailable = true;
    private volatile boolean rerankAvailable = true;
    private volatile boolean rerankFallback;
    private volatile int dimensions = DIMENSIONS;

    public FakeLlmService() {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext(LlmServiceApi.EMBEDDINGS, this::embeddings);
        server.createContext(LlmServiceApi.RERANK, this::rerank);
        server.start();
    }

    public String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    public void reset() {
        sameMeaning.clear();
        relevance.clear();
        embeddedTexts.clear();
        rerankRequests.clear();
        embeddingsAvailable = true;
        rerankAvailable = true;
        rerankFallback = false;
        dimensions = DIMENSIONS;
    }

    /** Both models answer 503 {@code LLM_UNAVAILABLE}. */
    public void becomeUnavailable() {
        embeddingsAvailable = false;
        rerankAvailable = false;
    }

    public void failRerank() {
        rerankAvailable = false;
    }

    /** The service has no reranker and ranks by embeddings, as its contract allows. */
    public void rerankByEmbeddings() {
        rerankFallback = true;
    }

    public void returnVectorsOfDimensions(int dimensions) {
        this.dimensions = dimensions;
    }

    /** Makes the embedding of one text equal to the embedding of the other. */
    public void treatAsSameMeaning(String text, String sameAs) {
        sameMeaning.put(text, sameAs);
    }

    public void setRelevance(String document, double score) {
        relevance.put(document, score);
    }

    /** Texts of every embeddings request, in the order the requests arrived. */
    public List<List<String>> embeddedTexts() {
        return List.copyOf(embeddedTexts);
    }

    public List<RerankRequest> rerankRequests() {
        return List.copyOf(rerankRequests);
    }

    private void embeddings(HttpExchange exchange) throws IOException {
        EmbeddingsRequest request = json.readValue(exchange.getRequestBody().readAllBytes(), EmbeddingsRequest.class);
        embeddedTexts.add(request.texts());
        if (!embeddingsAvailable) {
            respond(exchange, 503, "application/problem+json", PROBLEM_UNAVAILABLE);
            return;
        }
        List<List<Float>> vectors = request.texts().stream()
                .map(text -> vector(sameMeaning.getOrDefault(text, text)))
                .toList();
        respond(exchange, 200, "application/json",
                json.writeValueAsString(new EmbeddingsResponse("fake-embedding", dimensions, vectors)));
    }

    private void rerank(HttpExchange exchange) throws IOException {
        RerankRequest request = json.readValue(exchange.getRequestBody().readAllBytes(), RerankRequest.class);
        rerankRequests.add(request);
        if (!rerankAvailable) {
            respond(exchange, 503, "application/problem+json", PROBLEM_UNAVAILABLE);
            return;
        }
        List<RerankResult> results = new ArrayList<>();
        for (int index = 0; index < request.documents().size(); index++) {
            results.add(new RerankResult(
                    index, relevance.getOrDefault(request.documents().get(index), DEFAULT_RELEVANCE)));
        }
        results.sort((first, second) -> Double.compare(second.score(), first.score()));
        respond(exchange, 200, "application/json",
                json.writeValueAsString(new RerankResponse("fake-reranker", results, rerankFallback)));
    }

    private List<Float> vector(String text) {
        float[] counts = new float[dimensions];
        String padded = ' ' + text + ' ';
        for (int start = 0; start + 3 <= padded.length(); start++) {
            counts[Math.floorMod(padded.substring(start, start + 3).hashCode(), dimensions)]++;
        }
        double length = 0;
        for (float count : counts) {
            length += count * count;
        }
        length = Math.sqrt(length);
        List<Float> vector = new ArrayList<>(dimensions);
        for (float count : counts) {
            vector.add((float) (count / length));
        }
        return vector;
    }

    private static void respond(HttpExchange exchange, int status, String contentType, String body)
            throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", contentType);
        exchange.sendResponseHeaders(status, bytes.length);
        try (exchange) {
            exchange.getResponseBody().write(bytes);
        }
    }
}
