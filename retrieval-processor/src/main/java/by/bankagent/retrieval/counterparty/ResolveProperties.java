package by.bankagent.retrieval.counterparty;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import by.bankagent.contracts.retrieval.ResolveCounterpartyRequest;

/**
 * @param defaultLimit           number of candidates returned when the request names no limit
 * @param candidatePoolSize      number of index entries each of the trigram and vector stages may return
 * @param rerankPoolSize         number of best counterparties sent to the reranker
 * @param trigramThreshold       minimal trigram similarity of an entry to enter the candidate pool
 * @param matchThreshold         minimal score of a candidate; a counterparty below it is at most a look-alike
 * @param similarThreshold       minimal name similarity of a look-alike
 * @param vectorSimilarThreshold minimal cosine similarity of a look-alike found by its embedding only
 * @param ambiguityGap           the two best candidates are ambiguous when their scores differ by no more than this
 */
@Validated
@ConfigurationProperties("retrieval.resolve")
public record ResolveProperties(
        @Positive @Max(ResolveCounterpartyRequest.MAX_LIMIT) int defaultLimit,
        @Positive int candidatePoolSize,
        @Positive int rerankPoolSize,
        @DecimalMin("0") @DecimalMax("1") double trigramThreshold,
        @DecimalMin("0") @DecimalMax("1") double matchThreshold,
        @DecimalMin("0") @DecimalMax("1") double similarThreshold,
        @DecimalMin("0") @DecimalMax("1") double vectorSimilarThreshold,
        @DecimalMin("0") @DecimalMax("1") double ambiguityGap) {
}
