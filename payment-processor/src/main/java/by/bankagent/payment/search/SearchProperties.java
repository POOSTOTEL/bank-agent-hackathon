package by.bankagent.payment.search;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param defaultLimit         payments returned when the request sets no {@code limit}
 * @param lookalikeSuggestions most look-alike counterparties offered when a search finds nothing
 * @param summaryLimit         most matching payments added up into one summary, the newest first; a larger set
 *                             gives totals marked incomplete
 */
@ConfigurationProperties("payment-processor.search")
public record SearchProperties(int defaultLimit, int lookalikeSuggestions, int summaryLimit) {
}
