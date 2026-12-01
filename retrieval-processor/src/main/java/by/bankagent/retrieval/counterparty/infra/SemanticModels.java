package by.bankagent.retrieval.counterparty.infra;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.contracts.llm.EmbeddingsRequest;
import by.bankagent.contracts.llm.EmbeddingsResponse;
import by.bankagent.contracts.llm.RerankRequest;
import by.bankagent.contracts.llm.RerankResponse;
import by.bankagent.contracts.llm.RerankResult;
import by.bankagent.platform.error.ApiException;
import by.bankagent.retrieval.counterparty.Embedding;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * The embedding and rerank models behind {@code llm-service}. Both methods throw {@link ApiException}
 * when the service does not answer or answers off the contract.
 */
@Component
public class SemanticModels {

    private static final Logger log = LoggerFactory.getLogger(SemanticModels.class);

    private final LlmServiceClient llmService;

    SemanticModels(LlmServiceClient llmService) {
        this.llmService = llmService;
    }

    /**
     * @return embeddings in the order of the texts
     */
    public List<Embedding> embed(List<String> texts) {
        EmbeddingsResponse response = llmService.embeddings(new EmbeddingsRequest(texts));
        boolean usable = response.vectors().size() == texts.size()
                && response.vectors().stream().allMatch(vector -> vector.size() == Embedding.DIMENSIONS);
        if (!usable) {
            log.warn("llm-service returned {} vectors of {} dimensions for {} texts, expected {} dimensions",
                    response.vectors().size(), response.dimensions(), texts.size(), Embedding.DIMENSIONS);
            throw new ApiException(CommonErrorCode.DEPENDENCY_UNAVAILABLE);
        }
        return response.vectors().stream().map(Embedding::new).toList();
    }

    /**
     * @return relevance of every document to the query, in the order of the documents; empty when
     *         {@code llm-service} has no reranker and ranked by embeddings instead: such scores are not calibrated
     */
    public Optional<List<Double>> rerank(String query, List<String> documents) {
        RerankResponse response = llmService.rerank(new RerankRequest(query, documents, null));
        if (response.fallback()) {
            return Optional.empty();
        }
        List<Double> relevance = new ArrayList<>(Collections.nCopies(documents.size(), 0.0));
        for (RerankResult result : response.results()) {
            if (result.index() < 0 || result.index() >= documents.size()) {
                log.warn("llm-service reranked document {} of {}", result.index(), documents.size());
                throw new ApiException(CommonErrorCode.DEPENDENCY_UNAVAILABLE);
            }
            relevance.set(result.index(), result.score());
        }
        return Optional.of(relevance);
    }
}
