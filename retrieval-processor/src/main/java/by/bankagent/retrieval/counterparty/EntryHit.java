package by.bankagent.retrieval.counterparty;

/**
 * An index entry found by one of the search stages.
 *
 * @param similarity trigram similarity or cosine similarity to the query, depending on the stage
 */
public record EntryHit(CounterpartyEntry entry, double similarity) {
}
