package by.bankagent.contracts.llm;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Positive;
import org.jspecify.annotations.Nullable;

/**
 * @param topN number of best documents to return; all of them when null
 */
public record RerankRequest(@NotBlank String query, @NotEmpty List<String> documents, @Nullable @Positive Integer topN) {

    public RerankRequest {
        documents = documents == null ? List.of() : List.copyOf(documents);
    }
}
