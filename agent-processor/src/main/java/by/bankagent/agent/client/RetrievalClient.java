package by.bankagent.agent.client;

import by.bankagent.contracts.retrieval.NormalizeTextRequest;
import by.bankagent.contracts.retrieval.NormalizeTextResponse;
import by.bankagent.contracts.retrieval.ResolveCounterpartyRequest;
import by.bankagent.contracts.retrieval.ResolveCounterpartyResponse;
import by.bankagent.contracts.retrieval.RetrievalProcessorApi;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

@HttpExchange
public interface RetrievalClient {

    @PostExchange(RetrievalProcessorApi.NORMALIZE_TEXT)
    NormalizeTextResponse normalize(@RequestBody NormalizeTextRequest request);

    @PostExchange(RetrievalProcessorApi.RESOLVE_COUNTERPARTIES)
    ResolveCounterpartyResponse resolveCounterparties(
            @PathVariable long clientId, @RequestBody ResolveCounterpartyRequest request);
}
