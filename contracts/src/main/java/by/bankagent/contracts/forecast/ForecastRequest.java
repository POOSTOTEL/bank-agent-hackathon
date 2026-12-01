package by.bankagent.contracts.forecast;

import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.jspecify.annotations.Nullable;

/**
 * The horizon is given by at most one of {@code horizonDays} and {@code horizonDate};
 * with neither, it runs to the end of the current month.
 *
 * @param horizonDate     last day of the horizon, inclusive
 * @param account         forecast for this account only; all accounts of the client when null
 * @param plannedPayments debits the user intends to make within the horizon; null is read as empty
 */
public record ForecastRequest(
        @Nullable @Positive Integer horizonDays,
        @Nullable LocalDate horizonDate,
        @Nullable String account,
        List<@Valid PlannedPayment> plannedPayments) {

    public ForecastRequest {
        plannedPayments = plannedPayments == null ? List.of() : List.copyOf(plannedPayments);
    }
}
