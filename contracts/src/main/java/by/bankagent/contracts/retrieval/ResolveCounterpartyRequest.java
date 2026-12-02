package by.bankagent.contracts.retrieval;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.jspecify.annotations.Nullable;

/**
 * @param query name as the user wrote it, a UNP or an account number; null or blank lists the counterparties of
 *              the client by name
 * @param limit maximum number of candidates; the service default applies when null
 */
public record ResolveCounterpartyRequest(@Nullable String query, @Nullable @Min(1) @Max(MAX_LIMIT) Integer limit) {

    public static final int MAX_LIMIT = 20;
}
