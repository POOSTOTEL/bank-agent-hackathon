package by.bankagent.contracts.forecast;

import by.bankagent.contracts.common.ErrorCode;

/** Error codes of {@code forecast-processor}; texts live in the service's bundles. */
public enum ForecastErrorCode implements ErrorCode {
    /** Both {@code horizonDays} and {@code horizonDate} are given, or the horizon is not in the future. */
    FORECAST_HORIZON_INVALID(422),
    /** A planned payment has a non-positive amount or a date outside the horizon. */
    PLANNED_PAYMENT_INVALID(422);

    private final int httpStatus;

    ForecastErrorCode(int httpStatus) {
        this.httpStatus = httpStatus;
    }

    @Override
    public String code() {
        return name();
    }

    @Override
    public int httpStatus() {
        return httpStatus;
    }

    @Override
    public boolean retryable() {
        return false;
    }
}
