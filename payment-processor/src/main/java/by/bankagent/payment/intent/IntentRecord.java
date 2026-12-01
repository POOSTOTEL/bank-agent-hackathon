package by.bankagent.payment.intent;

import java.time.Duration;
import java.time.Instant;

import by.bankagent.payment.PaymentProcessorErrorCode;
import by.bankagent.platform.error.ApiException;
import org.jspecify.annotations.Nullable;

/**
 * An intent as stored, together with the mark of a signature call in flight.
 *
 * @param signatureClaimedAt when a confirmation started signing the document in the bank; null when none is running
 */
public record IntentRecord(Intent intent, @Nullable Instant signatureClaimedAt) {

    /**
     * While a signature is in flight the intent must not be cancelled, expired, superseded or signed again.
     *
     * @param claimTimeout after this long an unfinished signature is considered abandoned (the service died mid-call)
     */
    public boolean signatureInProgress(Instant now, Duration claimTimeout) {
        return signatureClaimedAt != null && now.isBefore(signatureClaimedAt.plus(claimTimeout));
    }

    public void requireNoSignatureInProgress(Instant now, Duration claimTimeout) {
        if (signatureInProgress(now, claimTimeout)) {
            throw new ApiException(PaymentProcessorErrorCode.CONFIRMATION_IN_PROGRESS);
        }
    }
}
