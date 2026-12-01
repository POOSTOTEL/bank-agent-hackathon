package by.bankagent.forecast.cashflow;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import by.bankagent.contracts.forecast.ExpectedDebitBasis;
import by.bankagent.contracts.forecast.ForecastConfidence;
import org.jspecify.annotations.Nullable;

/**
 * A debit counted in the forecast.
 *
 * @param recipient         null for a planned payment: the user names no requisites
 * @param sourceDocumentIds bank documents the expectation is derived from
 */
public record ExpectedOutflow(
        LocalDate date,
        BigDecimal amount,
        @Nullable String account,
        @Nullable Recipient recipient,
        @Nullable String description,
        ExpectedDebitBasis basis,
        ForecastConfidence confidence,
        List<Long> sourceDocumentIds) {

    public ExpectedOutflow {
        sourceDocumentIds = List.copyOf(sourceDocumentIds);
    }
}
