package by.bankagent.contracts.llm;

import java.util.List;

/**
 * @param results  best first
 * @param fallback no rerank provider is configured: the order comes from cosine similarity of embeddings
 */
public record RerankResponse(String model, List<RerankResult> results, boolean fallback) {

    public RerankResponse {
        results = List.copyOf(results);
    }
}
