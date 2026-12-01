package by.bankagent.retrieval.counterparty.infra;

import by.bankagent.contracts.llm.EmbeddingsRequest;
import by.bankagent.contracts.llm.EmbeddingsResponse;
import by.bankagent.contracts.llm.LlmServiceApi;
import by.bankagent.contracts.llm.RerankRequest;
import by.bankagent.contracts.llm.RerankResponse;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

@HttpExchange
interface LlmServiceClient {

    @PostExchange(LlmServiceApi.EMBEDDINGS)
    EmbeddingsResponse embeddings(@RequestBody EmbeddingsRequest request);

    @PostExchange(LlmServiceApi.RERANK)
    RerankResponse rerank(@RequestBody RerankRequest request);
}
