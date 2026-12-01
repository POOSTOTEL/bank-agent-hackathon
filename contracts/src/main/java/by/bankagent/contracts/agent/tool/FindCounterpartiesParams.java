package by.bankagent.contracts.agent.tool;

import by.bankagent.contracts.retrieval.ResolveCounterpartyRequest;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.jspecify.annotations.Nullable;

/**
 * @param query name as the user wrote it, or a UNP
 * @param limit maximum number of candidates
 */
public record FindCounterpartiesParams(@NotBlank String query, @Nullable @Min(1) @Max(ResolveCounterpartyRequest.MAX_LIMIT) Integer limit) {
}
