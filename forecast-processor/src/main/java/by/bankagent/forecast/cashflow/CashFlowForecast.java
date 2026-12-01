package by.bankagent.forecast.cashflow;

import java.math.BigDecimal;
import java.util.List;

import by.bankagent.contracts.forecast.ForecastGranularity;

/**
 * @param outflows         ordered by date
 * @param projectedBalance {@code currentBalance - totalOutflow}
 * @param shortfall        how much is missing at the end of the horizon; zero when {@code enough}
 * @param regularSeries    every regular series found in the history, including those with nothing due in the horizon
 */
public record CashFlowForecast(
        BigDecimal currentBalance,
        List<ExpectedOutflow> outflows,
        BigDecimal totalOutflow,
        BigDecimal projectedBalance,
        boolean enough,
        BigDecimal shortfall,
        ForecastGranularity granularity,
        List<BalanceSnapshot> balanceLine,
        List<SeriesProjection> regularSeries) {

    public CashFlowForecast {
        outflows = List.copyOf(outflows);
        balanceLine = List.copyOf(balanceLine);
        regularSeries = List.copyOf(regularSeries);
    }
}
