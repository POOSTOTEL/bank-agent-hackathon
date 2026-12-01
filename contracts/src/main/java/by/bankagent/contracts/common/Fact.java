package by.bankagent.contracts.common;

import java.util.List;

/** A statement backed by data from the API. A statement without a source is an {@link Assumption}, not a fact. */
public record Fact(String text, List<SourceRef> sources) {

    public Fact {
        sources = List.copyOf(sources);
        if (sources.isEmpty()) {
            throw new IllegalArgumentException("A fact must name at least one source: " + text);
        }
    }
}
