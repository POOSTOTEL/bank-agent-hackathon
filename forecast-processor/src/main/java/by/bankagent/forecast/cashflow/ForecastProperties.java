package by.bankagent.forecast.cashflow;

import java.time.ZoneId;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param zone               time zone of the bank: it decides what "today" and the day of a debit are
 * @param currency           ISO 4217 alphabetic code the forecast is computed in
 * @param historyMonths      how far back payments are read to look for regular debits
 * @param shortHistoryMonths a history starting later than this many months ago is reported as a data gap
 * @param maxHorizonDays     longest horizon accepted
 * @param dailyLineMaxDays   longest horizon whose balance line has a point per day; a longer one gets a point per month
 */
@ConfigurationProperties("forecast")
@Validated
public record ForecastProperties(
        @NotNull ZoneId zone,
        @NotBlank String currency,
        @Positive int historyMonths,
        @Positive int shortHistoryMonths,
        @Positive int maxHorizonDays,
        @Positive int dailyLineMaxDays,
        @NotNull @Valid RegularityRules regularity) {
}
