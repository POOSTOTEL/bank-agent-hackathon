package by.bankagent.contracts.forecast;

import java.time.LocalDate;

import by.bankagent.contracts.common.Money;
import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;

/**
 * A payment the user intends to make and wants included in the forecast.
 *
 * @param date        day of the payment; today when null
 * @param description what the payment is, in the user's words
 */
public record PlannedPayment(@NotNull Money amount, @Nullable LocalDate date, @Nullable String description) {
}
