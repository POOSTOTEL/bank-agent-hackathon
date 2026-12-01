package by.bankagent.audit.journal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.YearMonth;

import org.junit.jupiter.api.Test;

class MonthPartitionTest {

    @Test
    void coversTheWholeMonthOfTheInstant() {
        MonthPartition december = MonthPartition.of(Instant.parse("2026-12-15T10:00:00Z"));

        assertThat(december.month()).isEqualTo(YearMonth.of(2026, 12));
        assertThat(december.from()).isEqualTo(Instant.parse("2026-12-01T00:00:00Z"));
        assertThat(december.to()).isEqualTo(Instant.parse("2027-01-01T00:00:00Z"));
    }

    @Test
    void theLastInstantOfAMonthBelongsToItAndTheNextInstantToTheFollowingMonth() {
        assertThat(MonthPartition.of(Instant.parse("2026-12-31T23:59:59.999999999Z")).month())
                .isEqualTo(YearMonth.of(2026, 12));
        assertThat(MonthPartition.of(Instant.parse("2027-01-01T00:00:00Z")).month())
                .isEqualTo(YearMonth.of(2027, 1));
    }

    @Test
    void countsMonthsInUtcWhateverTheOffsetOfTheSource() {
        Instant newYearInMinsk = OffsetDateTime.parse("2027-01-01T01:30:00+03:00").toInstant();

        assertThat(MonthPartition.of(newYearInMinsk).month()).isEqualTo(YearMonth.of(2026, 12));
    }

    @Test
    void namesTheTableByYearAndTwoDigitMonth() {
        assertThat(new MonthPartition(YearMonth.of(2027, 3)).tableName()).isEqualTo("audit_event_2027_03");
        assertThat(new MonthPartition(YearMonth.of(2026, 12)).tableName()).isEqualTo("audit_event_2026_12");
    }

    @Test
    void theMonthAfterDecemberIsJanuaryOfTheNextYear() {
        MonthPartition january = new MonthPartition(YearMonth.of(2026, 12)).next();

        assertThat(january).isEqualTo(new MonthPartition(YearMonth.of(2027, 1)));
        assertThat(january.tableName()).isEqualTo("audit_event_2027_01");
    }

    @Test
    void februaryOfALeapYearEndsOnTheFirstOfMarch() {
        MonthPartition february = new MonthPartition(YearMonth.of(2028, 2));

        assertThat(february.from()).isEqualTo(Instant.parse("2028-02-01T00:00:00Z"));
        assertThat(february.to()).isEqualTo(Instant.parse("2028-03-01T00:00:00Z"));
    }
}
