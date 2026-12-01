package by.bankagent.contracts.retrieval;

import java.util.List;

import jakarta.validation.Valid;

/**
 * @param items null is read as empty
 */
public record GlossaryTermList(List<@Valid GlossaryTerm> items) {

    public GlossaryTermList {
        items = items == null ? List.of() : List.copyOf(items);
    }
}
