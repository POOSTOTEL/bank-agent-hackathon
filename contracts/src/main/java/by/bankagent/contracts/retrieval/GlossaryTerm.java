package by.bankagent.contracts.retrieval;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * @param language ISO 639-1 code of the term, for example {@code ru}
 */
public record GlossaryTerm(
        @NotBlank String term,
        @NotBlank String canonical,
        @NotNull GlossaryCategory category,
        @NotBlank String language) {
}
