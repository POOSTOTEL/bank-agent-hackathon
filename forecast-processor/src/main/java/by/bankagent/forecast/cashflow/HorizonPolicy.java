package by.bankagent.forecast.cashflow;

import java.time.LocalDate;
import java.time.YearMonth;

import by.bankagent.contracts.forecast.ForecastErrorCode;
import by.bankagent.platform.error.ApiException;
import org.jspecify.annotations.Nullable;

/** Decides the last day of the forecast horizon. */
final class HorizonPolicy {

    private final int maxHorizonDays;

    HorizonPolicy(int maxHorizonDays) {
        this.maxHorizonDays = maxHorizonDays;
    }

    /**
     * {@code horizonDays} counts from today, so one day means "through tomorrow"; with neither value
     * the horizon runs to the end of the current month.
     */
    LocalDate lastDay(LocalDate today, @Nullable Integer horizonDays, @Nullable LocalDate horizonDate) {
        if (horizonDays != null && horizonDate != null) {
            throw invalidHorizon();
        }
        if (horizonDays != null) {
            if (horizonDays < 1 || horizonDays > maxHorizonDays) {
                throw invalidHorizon();
            }
            return today.plusDays(horizonDays);
        }
        if (horizonDate != null) {
            if (horizonDate.isBefore(today) || horizonDate.isAfter(today.plusDays(maxHorizonDays))) {
                throw invalidHorizon();
            }
            return horizonDate;
        }
        return YearMonth.from(today).atEndOfMonth();
    }

    private ApiException invalidHorizon() {
        return new ApiException(ForecastErrorCode.FORECAST_HORIZON_INVALID, maxHorizonDays);
    }
}
