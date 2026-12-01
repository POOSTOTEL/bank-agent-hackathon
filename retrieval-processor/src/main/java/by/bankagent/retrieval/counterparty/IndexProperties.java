package by.bankagent.retrieval.counterparty;

import java.time.Duration;
import java.time.Period;
import java.time.ZoneId;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param ttl                    how long the index of a client is served before it is rebuilt from the bank
 * @param embeddingRetryInterval how soon an index left without embeddings is rebuilt
 * @param embeddingBatchSize     number of names sent to {@code llm-service} in one embeddings request
 * @param historyDepth           how far back payments are read to find recipients absent from the directory
 * @param zone                   time zone of the bank, for the start date of the payment history
 */
@Validated
@ConfigurationProperties("retrieval.index")
public record IndexProperties(
        @NotNull Duration ttl,
        @NotNull Duration embeddingRetryInterval,
        @Positive int embeddingBatchSize,
        @NotNull Period historyDepth,
        @NotNull ZoneId zone) {
}
