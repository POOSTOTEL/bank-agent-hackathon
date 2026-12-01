package by.bankagent.forecast.cashflow;

import java.math.BigDecimal;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

/**
 * Thresholds that make a run of payments to one recipient a regular payment.
 *
 * @param minOccurrences          how many payments in a row make a rhythm
 * @param monthlyStepMinDays      shortest gap between two monthly payments, inclusive
 * @param monthlyStepMaxDays      longest gap between two monthly payments, inclusive
 * @param weeklyStepToleranceDays how far a weekly gap may differ from seven days, inclusive
 * @param amountTolerance         largest deviation of an amount from the median, as a fraction of the median, inclusive
 * @param overdueGraceDays        how long an expected payment may be late before the series is considered ended
 */
public record RegularityRules(
        @Min(2) int minOccurrences,
        @Min(1) int monthlyStepMinDays,
        @Min(1) int monthlyStepMaxDays,
        @PositiveOrZero int weeklyStepToleranceDays,
        @NotNull @PositiveOrZero BigDecimal amountTolerance,
        @PositiveOrZero int overdueGraceDays) {

    static final int DAYS_PER_WEEK = 7;

    boolean isStepOf(Rhythm rhythm, long days) {
        return switch (rhythm) {
            case MONTHLY -> days >= monthlyStepMinDays && days <= monthlyStepMaxDays;
            case WEEKLY -> Math.abs(days - DAYS_PER_WEEK) <= weeklyStepToleranceDays;
        };
    }

    /** How far from the expected day a payment of the rhythm may fall and still be that payment. */
    int dateToleranceDays(Rhythm rhythm) {
        return switch (rhythm) {
            case MONTHLY -> monthlyStepMaxDays - monthlyStepMinDays;
            case WEEKLY -> weeklyStepToleranceDays;
        };
    }

    boolean isCloseAmount(BigDecimal amount, BigDecimal typicalAmount) {
        BigDecimal allowedDeviation = typicalAmount.multiply(amountTolerance);
        return amount.subtract(typicalAmount).abs().compareTo(allowedDeviation) <= 0;
    }
}
