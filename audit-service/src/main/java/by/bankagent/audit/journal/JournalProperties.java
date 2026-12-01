package by.bankagent.audit.journal;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param maxEventAge            an event older than this is refused: with the topic kept for 14 days it can only be a publisher's mistake
 * @param partitionCheckInterval how often the partitions of the current and the next month are checked and created
 */
@ConfigurationProperties("audit.journal")
public record JournalProperties(Duration maxEventAge, Duration partitionCheckInterval) {
}
