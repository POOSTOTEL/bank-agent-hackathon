package by.bankagent.forecast.cashflow;

import static by.bankagent.forecast.cashflow.TestData.LANDLORD;
import static by.bankagent.forecast.cashflow.TestData.executed;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class RegularSeriesTest {

    private static final BigDecimal AMOUNT = new BigDecimal("950.00");

    @Test
    void continuesMonthlyRhythmOnUsualDayOfMonth() {
        RegularSeries series = monthly("2026-09-04", "2026-10-05", "2026-11-04");

        assertThat(series.nextExpectedDate()).isEqualTo(LocalDate.parse("2026-12-04"));
        assertThat(series.expectedDates(LocalDate.parse("2027-02-04"))).containsExactly(
                LocalDate.parse("2026-12-04"), LocalDate.parse("2027-01-04"), LocalDate.parse("2027-02-04"));
    }

    @Test
    void expectsNothingBeforeNextRhythmDay() {
        RegularSeries series = monthly("2026-09-04", "2026-10-04", "2026-11-04");

        assertThat(series.expectedDates(LocalDate.parse("2026-12-03"))).isEmpty();
    }

    @Test
    void movesPaymentDueOn31stToLastDayOfFebruaryAndBack() {
        RegularSeries series = monthly("2026-10-31", "2026-11-30", "2026-12-31", "2027-01-31");

        assertThat(series.expectedDates(LocalDate.parse("2027-04-30"))).containsExactly(
                LocalDate.parse("2027-02-28"), LocalDate.parse("2027-03-31"), LocalDate.parse("2027-04-30"));
    }

    @Test
    void keepsDay31AfterPaymentMadeOnLastDayOfFebruary() {
        RegularSeries series = monthly("2026-12-31", "2027-01-31", "2027-02-28");

        assertThat(series.nextExpectedDate()).isEqualTo(LocalDate.parse("2027-03-31"));
    }

    @Test
    void skipsMonthAlreadyPaidAheadOfItsFirstDay() {
        RegularSeries series = monthly("2026-09-01", "2026-10-01", "2026-10-31");

        assertThat(series.nextExpectedDate()).isEqualTo(LocalDate.parse("2026-12-01"));
    }

    @Test
    void continuesWeeklyRhythmEverySevenDays() {
        RegularSeries series = new RegularSeries(
                Rhythm.WEEKLY,
                List.of(
                        executed(1, "2026-11-09", "950.00", LANDLORD),
                        executed(2, "2026-11-16", "950.00", LANDLORD),
                        executed(3, "2026-11-24", "950.00", LANDLORD)),
                AMOUNT);

        assertThat(series.expectedDates(LocalDate.parse("2026-12-15"))).containsExactly(
                LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-08"), LocalDate.parse("2026-12-15"));
    }

    @Test
    void reportsFixedAmountOnlyWhenAllAmountsAreEqual() {
        RegularSeries fixed = monthly("2026-09-04", "2026-10-04", "2026-11-04");
        RegularSeries varying = new RegularSeries(
                Rhythm.MONTHLY,
                List.of(
                        executed(1, "2026-09-04", "950.00", LANDLORD),
                        executed(2, "2026-10-04", "950.01", LANDLORD),
                        executed(3, "2026-11-04", "950.00", LANDLORD)),
                AMOUNT);

        assertThat(fixed.hasFixedAmount()).isTrue();
        assertThat(varying.hasFixedAmount()).isFalse();
    }

    private static RegularSeries monthly(String... dates) {
        List<ExecutedPayment> payments = new ArrayList<>();
        for (int index = 0; index < dates.length; index++) {
            payments.add(executed(index + 1L, dates[index], "950.00", LANDLORD));
        }
        return new RegularSeries(Rhythm.MONTHLY, payments, AMOUNT);
    }
}
