package by.bankagent.forecast.cashflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;

import by.bankagent.contracts.forecast.ForecastErrorCode;
import by.bankagent.platform.error.ApiException;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class HorizonPolicyTest {

    private static final LocalDate TODAY = LocalDate.parse("2026-12-01");
    private static final int MAX_HORIZON_DAYS = 366;

    private final HorizonPolicy policy = new HorizonPolicy(MAX_HORIZON_DAYS);

    @Test
    void runsToEndOfCurrentMonthByDefault() {
        assertThat(policy.lastDay(TODAY, null, null)).isEqualTo(LocalDate.parse("2026-12-31"));
        assertThat(policy.lastDay(LocalDate.parse("2027-02-28"), null, null)).isEqualTo(LocalDate.parse("2027-02-28"));
    }

    @Test
    void countsHorizonDaysFromToday() {
        assertThat(policy.lastDay(TODAY, 1, null)).isEqualTo(LocalDate.parse("2026-12-02"));
        assertThat(policy.lastDay(TODAY, MAX_HORIZON_DAYS, null)).isEqualTo(LocalDate.parse("2027-12-02"));
    }

    @Test
    void acceptsHorizonDateFromTodayToLongestHorizon() {
        assertThat(policy.lastDay(TODAY, null, TODAY)).isEqualTo(TODAY);
        assertThat(policy.lastDay(TODAY, null, LocalDate.parse("2027-12-02"))).isEqualTo(LocalDate.parse("2027-12-02"));
    }

    @Test
    void rejectsBothHorizonsGiven() {
        assertInvalidHorizon(() -> policy.lastDay(TODAY, 7, LocalDate.parse("2026-12-08")));
    }

    @Test
    void rejectsHorizonDaysOutsideAllowedRange() {
        assertInvalidHorizon(() -> policy.lastDay(TODAY, 0, null));
        assertInvalidHorizon(() -> policy.lastDay(TODAY, MAX_HORIZON_DAYS + 1, null));
    }

    @Test
    void rejectsHorizonDateInThePastOrTooFar() {
        assertInvalidHorizon(() -> policy.lastDay(TODAY, null, LocalDate.parse("2026-11-30")));
        assertInvalidHorizon(() -> policy.lastDay(TODAY, null, LocalDate.parse("2027-12-03")));
    }

    private static void assertInvalidHorizon(ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, exception -> {
            assertThat(exception.errorCode()).isEqualTo(ForecastErrorCode.FORECAST_HORIZON_INVALID);
            assertThat(exception.messageArguments()).containsExactly(MAX_HORIZON_DAYS);
        });
    }
}
