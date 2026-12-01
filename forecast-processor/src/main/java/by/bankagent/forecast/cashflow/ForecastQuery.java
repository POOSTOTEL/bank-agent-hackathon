package by.bankagent.forecast.cashflow;

import java.time.LocalDate;
import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * What the caller asked to forecast; at most one of {@code horizonDays} and {@code horizonDate} is expected.
 *
 * @param account limit the forecast to this account; all accounts when null
 */
public record ForecastQuery(
        @Nullable Integer horizonDays,
        @Nullable LocalDate horizonDate,
        @Nullable String account,
        List<PlannedDebit> plannedDebits) {

    public ForecastQuery {
        plannedDebits = List.copyOf(plannedDebits);
    }
}
