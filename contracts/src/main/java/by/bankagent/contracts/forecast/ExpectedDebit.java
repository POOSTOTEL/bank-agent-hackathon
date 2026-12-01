package by.bankagent.contracts.forecast;

import java.time.LocalDate;
import java.util.List;

import by.bankagent.contracts.common.Money;
import org.jspecify.annotations.Nullable;

/**
 * A debit expected within the forecast horizon.
 *
 * @param account           account to be debited; null when unknown (a planned payment without an account)
 * @param recipientName     null for a planned payment the user did not address
 * @param description       purpose of the payment or the user's description of a planned one
 * @param sourceDocumentIds documents the expectation is derived from; empty for a planned payment
 */
public record ExpectedDebit(
        LocalDate date,
        Money amount,
        @Nullable String account,
        @Nullable String recipientName,
        @Nullable String recipientUnp,
        @Nullable String description,
        ExpectedDebitBasis basis,
        ForecastConfidence confidence,
        List<Long> sourceDocumentIds) {

    public ExpectedDebit {
        sourceDocumentIds = List.copyOf(sourceDocumentIds);
    }
}
