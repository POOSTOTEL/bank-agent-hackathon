package by.bankagent.contracts.llm;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;

public record EmbeddingsRequest(@NotEmpty List<String> texts) {

    public EmbeddingsRequest {
        texts = texts == null ? List.of() : List.copyOf(texts);
    }
}
