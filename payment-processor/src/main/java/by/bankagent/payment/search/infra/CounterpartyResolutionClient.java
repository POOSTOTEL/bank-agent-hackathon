package by.bankagent.payment.search.infra;

import by.bankagent.contracts.retrieval.ResolveCounterpartyRequest;
import by.bankagent.contracts.retrieval.ResolveCounterpartyResponse;
import by.bankagent.contracts.retrieval.RetrievalProcessorApi;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

@HttpExchange
public interface CounterpartyResolutionClient {

    @PostExchange(RetrievalProcessorApi.RESOLVE_COUNTERPARTIES)
    ResolveCounterpartyResponse resolve(@PathVariable long clientId, @RequestBody ResolveCounterpartyRequest request);
}
