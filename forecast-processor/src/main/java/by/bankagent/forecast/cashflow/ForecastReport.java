package by.bankagent.forecast.cashflow;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * A computed forecast together with the data it was computed from, so that every figure can be explained.
 *
 * @param calculatedAt       moment the balances were requested
 * @param historyFrom        first day of the payment history that was read
 * @param shortHistoryBoundary a history whose first payment is later than this day is too short to trust
 * @param funds              balances counted in the forecast
 * @param otherCurrencyFunds balances left out because they are not in the forecast currency
 */
public record ForecastReport(
        Instant calculatedAt,
        LocalDate today,
        LocalDate horizonTo,
        LocalDate historyFrom,
        LocalDate shortHistoryBoundary,
        String currency,
        List<AccountFunds> funds,
        List<AccountFunds> otherCurrencyFunds,
        List<UnavailableFunds> unavailableFunds,
        PaymentHistory history,
        List<PlannedDebit> plannedDebits,
        CashFlowForecast forecast) {

    public ForecastReport {
        funds = List.copyOf(funds);
        otherCurrencyFunds = List.copyOf(otherCurrencyFunds);
        unavailableFunds = List.copyOf(unavailableFunds);
        plannedDebits = List.copyOf(plannedDebits);
    }
}
