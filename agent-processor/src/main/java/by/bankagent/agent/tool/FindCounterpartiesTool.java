package by.bankagent.agent.tool;

import by.bankagent.agent.client.RetrievalClient;
import by.bankagent.agent.text.AgentMessages;
import by.bankagent.agent.trace.FoundReference;
import by.bankagent.agent.trace.ReferenceKind;
import by.bankagent.contracts.agent.tool.AgentTool;
import by.bankagent.contracts.agent.tool.FindCounterpartiesParams;
import by.bankagent.contracts.agent.tool.ToolResult;
import by.bankagent.contracts.common.SourceRef;
import by.bankagent.contracts.common.Suggestion;
import by.bankagent.contracts.common.SuggestionType;
import by.bankagent.contracts.retrieval.CounterpartyAccount;
import by.bankagent.contracts.retrieval.CounterpartyCandidate;
import by.bankagent.contracts.retrieval.ResolveCounterpartyRequest;
import by.bankagent.contracts.retrieval.ResolveCounterpartyResponse;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

@Component
class FindCounterpartiesTool implements ToolHandler<FindCounterpartiesParams> {

    private final RetrievalClient retrieval;
    private final AgentMessages messages;

    FindCounterpartiesTool(RetrievalClient retrieval, AgentMessages messages) {
        this.retrieval = retrieval;
        this.messages = messages;
    }

    @Override
    public AgentTool tool() {
        return AgentTool.FIND_COUNTERPARTIES;
    }

    @Override
    public ToolOutcome execute(FindCounterpartiesParams parameters, ToolCallContext context) {
        ResolveCounterpartyResponse found = retrieval.resolveCounterparties(
                context.clientId(), new ResolveCounterpartyRequest(parameters.query(), parameters.limit()));
        List<SourceRef> sources = found.candidates().stream().map(FindCounterpartiesTool::source).distinct().toList();
        List<FoundReference> references = found.candidates().stream()
                .limit(ReferenceLimits.PER_STEP)
                .map(candidate -> reference(candidate, context.stepId()))
                .toList();
        boolean listing = parameters.query() == null || parameters.query().isBlank();
        List<Suggestion> suggestions = listing ? List.of() : suggestions(found);
        return ToolOutcome.of(ToolResult.success(found, sources, suggestions), summary(found, parameters.query()))
                .withReferences(references);
    }

    private List<Suggestion> suggestions(ResolveCounterpartyResponse found) {
        if (!found.candidates().isEmpty()) {
            return List.of();
        }
        if (found.similar().isEmpty()) {
            return List.of(new Suggestion(
                    SuggestionType.RELAX_FILTERS, messages.text("tool.suggestion.refine-counterparty"), null, null, null));
        }
        return found.similar().stream()
                .map(similar -> new Suggestion(
                        SuggestionType.SIMILAR_COUNTERPARTY,
                        messages.text("tool.suggestion.similar-counterparty", similar.name(), similar.unp()),
                        null, null, similar.name()))
                .toList();
    }

    private String summary(ResolveCounterpartyResponse found, @Nullable String query) {
        if (!found.candidates().isEmpty()) {
            return messages.text(
                    "tool.summary.counterparties.found", String.valueOf(found.candidates().size()), names(found.candidates()));
        }
        if (query == null || query.isBlank()) {
            return messages.text("tool.summary.counterparties.empty-directory");
        }
        return found.similar().isEmpty()
                ? messages.text("tool.summary.counterparties.none", query)
                : messages.text("tool.summary.counterparties.similar", names(found.similar()));
    }

    private static String names(List<CounterpartyCandidate> candidates) {
        return candidates.stream().map(CounterpartyCandidate::name).collect(Collectors.joining(", "));
    }

    private static SourceRef source(CounterpartyCandidate candidate) {
        if (candidate.counterpartyId() != null) {
            return SourceRef.counterparty(candidate.counterpartyId());
        }
        return SourceRef.paymentDocument(candidate.sourceDocumentId(), null);
    }

    private static FoundReference reference(CounterpartyCandidate candidate, String stepId) {
        Map<String, Object> attributes = new LinkedHashMap<>();
        attributes.put("name", candidate.name());
        attributes.put("unp", candidate.unp());
        if (candidate.counterpartyId() != null) {
            attributes.put("counterpartyId", candidate.counterpartyId());
        }
        if (candidate.sourceDocumentId() != null) {
            attributes.put("sourceDocumentId", candidate.sourceDocumentId());
        }
        attributes.put("accounts", candidate.accounts().stream().map(CounterpartyAccount::account).toList());
        return new FoundReference(ReferenceKind.COUNTERPARTY, stepId, attributes);
    }
}
