package by.bankagent.contracts.agent.tool;

import java.time.LocalDate;
import java.util.List;

import by.bankagent.contracts.forecast.PlannedPayment;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.jspecify.annotations.Nullable;

/**
 * Arguments of {@code forecast_cash_flow}; the same fields as {@code ForecastRequest}.
 *
 * @param horizonDays     length of the horizon in days; at most one of this and {@code horizonDate} is set,
 *                        with neither the horizon runs to the end of the current month
 * @param horizonDate     last day of the horizon, inclusive
 * @param account         forecast for one account; all accounts when null
 * @param plannedPayments payments the user is about to make and wants taken into account
 */
public record ForecastCashFlowParams(
        @Nullable @Positive Integer horizonDays,
        @Nullable LocalDate horizonDate,
        @Nullable String account,
        @Nullable List<@Valid PlannedPayment> plannedPayments) {
}
