package by.bankagent.forecast.cashflow;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.jspecify.annotations.Nullable;

/** A document signed and accepted by the bank whose amount is not debited yet. */
public record AcceptedDocument(
        long documentId,
        @Nullable LocalDate documentDate,
        BigDecimal amount,
        @Nullable String payerAccount,
        Recipient recipient,
        @Nullable String purpose) {

    public AcceptedDocument {
        amount = Kopecks.round(amount);
    }
}
