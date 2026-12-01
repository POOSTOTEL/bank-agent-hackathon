package by.bankagent.forecast.cashflow;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.jspecify.annotations.Nullable;

/**
 * A payment document of the client that matters for the forecast, as the bank returned it.
 *
 * @param executionDate day of the debit in the bank's time zone; null until the document is executed
 * @param currency      ISO 4217 alphabetic code; null when the bank returned none
 */
public record BankDocument(
        long documentId,
        State state,
        @Nullable String reference,
        @Nullable LocalDate documentDate,
        @Nullable LocalDate executionDate,
        @Nullable BigDecimal amount,
        @Nullable String currency,
        @Nullable String payerAccount,
        Recipient recipient,
        @Nullable String purpose) {

    public enum State {
        /** Debited from the account. */
        EXECUTED,
        /** Signed and accepted by the bank, not debited yet. */
        ACCEPTED
    }
}
