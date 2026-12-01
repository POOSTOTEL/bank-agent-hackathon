package by.bankagent.retrieval.counterparty.api;

import by.bankagent.contracts.retrieval.RefreshIndexResponse;
import by.bankagent.contracts.retrieval.ResolveCounterpartyRequest;
import by.bankagent.contracts.retrieval.ResolveCounterpartyResponse;
import by.bankagent.contracts.retrieval.RetrievalProcessorApi;
import by.bankagent.retrieval.counterparty.CounterpartyIndex;
import by.bankagent.retrieval.counterparty.CounterpartyResolver;
import by.bankagent.retrieval.counterparty.IndexState;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class CounterpartyController {

    private final CounterpartyResolver resolver;
    private final CounterpartyIndex index;

    CounterpartyController(CounterpartyResolver resolver, CounterpartyIndex index) {
        this.resolver = resolver;
        this.index = index;
    }

    @PostMapping(RetrievalProcessorApi.RESOLVE_COUNTERPARTIES)
    ResolveCounterpartyResponse resolve(
            @PathVariable("clientId") long clientId, @Valid @RequestBody ResolveCounterpartyRequest request) {
        return resolver.resolve(clientId, request.query(), request.limit());
    }

    @PostMapping(RetrievalProcessorApi.REFRESH_INDEX)
    RefreshIndexResponse refresh(@PathVariable("clientId") long clientId) {
        IndexState state = index.refresh(clientId);
        return new RefreshIndexResponse(clientId, state.entries(), state.refreshedAt());
    }
}
