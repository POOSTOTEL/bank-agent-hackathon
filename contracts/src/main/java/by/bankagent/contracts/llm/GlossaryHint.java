package by.bankagent.contracts.llm;

import jakarta.validation.constraints.NotBlank;

/**
 * @param term      jargon or abbreviation found in the user's text
 * @param canonical what it means
 */
public record GlossaryHint(@NotBlank String term, @NotBlank String canonical) {
}
