package by.bankagent.forecast.cashflow;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.jspecify.annotations.Nullable;

/**
 * A payment the bank has debited.
 *
 * @param date day of the debit in the bank's time zone
 */
public record ExecutedPayment(
        long documentId,
        @Nullable String reference,
        LocalDate date,
        BigDecimal amount,
        @Nullable String payerAccount,
        Recipient recipient,
        @Nullable String purpose) {

    public ExecutedPayment {
        amount = Kopecks.round(amount);
    }
}
