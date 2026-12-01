package by.bankagent.contracts.llm;

import java.util.List;

/**
 * @param dimensions length of every vector
 * @param vectors    L2-normalized vectors in the order of the request texts
 */
public record EmbeddingsResponse(String model, int dimensions, List<List<Float>> vectors) {

    public EmbeddingsResponse {
        vectors = vectors.stream().map(List::copyOf).toList();
    }
}
