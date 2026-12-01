package by.bankagent.contracts.common;

import java.time.LocalDate;

import org.jspecify.annotations.Nullable;

/**
 * An alternative offered when a search returned nothing.
 *
 * @param text         localized wording of the suggestion
 * @param dateFrom     start of the proposed period, for {@link SuggestionType#WIDEN_PERIOD}
 * @param dateTo       end of the proposed period, for {@link SuggestionType#WIDEN_PERIOD}
 * @param counterparty name to search for instead, for {@link SuggestionType#SIMILAR_COUNTERPARTY}
 */
public record Suggestion(
        SuggestionType type,
        String text,
        @Nullable LocalDate dateFrom,
        @Nullable LocalDate dateTo,
        @Nullable String counterparty) {
}
