package by.bankagent.payment.intent;

import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.common.SourceRef;
import org.jspecify.annotations.Nullable;

/**
 * A bank payment document a new payment is based on. A draft may have any requisite unfilled.
 *
 * @param reference bank reference of the document, when the bank has assigned one
 * @param currency  ISO 4217 code of {@code amount}
 */
public record SourceDocument(
        long documentId,
        @Nullable String reference,
        @Nullable Money amount,
        @Nullable String currency,
        @Nullable String purpose,
        @Nullable String payerAccount,
        RecipientRecord recipient,
        TechnicalRequisites technical) {

    public SourceRef source() {
        return SourceRef.paymentDocument(documentId, reference);
    }
}
