package by.bankagent.retrieval.counterparty;

import java.util.List;
import java.util.stream.Collectors;

/** A text embedding as returned by {@code llm-service}. */
public record Embedding(List<Float> values) {

    /** Number of dimensions of the {@code embedding} column and of the embedding model. */
    public static final int DIMENSIONS = 1024;

    public Embedding {
        values = List.copyOf(values);
    }

    /** The pgvector text form: {@code [0.1,0.2]}. */
    public String toVectorLiteral() {
        return values.stream().map(String::valueOf).collect(Collectors.joining(",", "[", "]"));
    }
}
