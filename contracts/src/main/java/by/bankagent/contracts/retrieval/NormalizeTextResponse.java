package by.bankagent.contracts.retrieval;

import java.util.List;

/**
 * @param normalizedText the text with found terms replaced by their canonical forms; the original wording
 *                       is otherwise kept, the expansions are hints for the model
 */
public record NormalizeTextResponse(String originalText, String normalizedText, List<GlossaryMatch> terms) {

    public NormalizeTextResponse {
        terms = List.copyOf(terms);
    }
}
