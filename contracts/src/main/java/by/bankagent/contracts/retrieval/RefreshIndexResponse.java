package by.bankagent.contracts.retrieval;

import java.time.Instant;

/**
 * @param entries number of counterparty entries in the client's index after the refresh
 */
public record RefreshIndexResponse(long clientId, int entries, Instant refreshedAt) {
}
