package by.bankagent.contracts.agent.tool;

import by.bankagent.contracts.retrieval.ResolveCounterpartyRequest;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.jspecify.annotations.Nullable;

/**
 * @param query name as the user wrote it, or a UNP; null or blank lists the counterparties of the client
 * @param limit maximum number of candidates
 */
public record FindCounterpartiesParams(@Nullable String query, @Nullable @Min(1) @Max(ResolveCounterpartyRequest.MAX_LIMIT) Integer limit) {
}
