package by.bankagent.contracts.retrieval;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.jspecify.annotations.Nullable;

/**
 * @param query name as the user wrote it, a UNP or an account number
 * @param limit maximum number of candidates; the service default applies when null
 */
public record ResolveCounterpartyRequest(@NotBlank String query, @Nullable @Min(1) @Max(MAX_LIMIT) Integer limit) {

    public static final int MAX_LIMIT = 20;
}
