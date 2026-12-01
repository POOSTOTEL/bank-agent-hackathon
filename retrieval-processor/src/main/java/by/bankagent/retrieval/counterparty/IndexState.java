package by.bankagent.retrieval.counterparty;

import java.time.Instant;

/**
 * @param entries  number of entries in the client's index
 * @param embedded false while some entries have no embedding: {@code llm-service} was unavailable during the refresh
 */
public record IndexState(Instant refreshedAt, int entries, boolean embedded) {
}
