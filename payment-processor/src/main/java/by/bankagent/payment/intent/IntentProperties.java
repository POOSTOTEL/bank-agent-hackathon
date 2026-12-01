package by.bankagent.payment.intent;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param timeToLive            how long a prepared payment waits for the user's confirmation
 * @param otpAttempts           wrong codes allowed before the intent fails
 * @param signatureClaimTimeout after this long an unfinished signature call is considered abandoned;
 *                              must exceed the read timeout of the {@code bank-adapter} client
 * @param expiryBatchSize       overdue intents closed by one run of the expiry task
 * @param listLimit             most intents returned by the list of a client's intents
 */
@ConfigurationProperties("payment-processor.intent")
public record IntentProperties(
        Duration timeToLive,
        int otpAttempts,
        Duration signatureClaimTimeout,
        int expiryBatchSize,
        int listLimit) {
}
