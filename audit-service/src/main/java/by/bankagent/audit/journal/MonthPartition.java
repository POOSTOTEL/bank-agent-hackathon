package by.bankagent.audit.journal;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/** One calendar month of the journal, stored as a partition of {@code audit_event}. Months are counted in UTC. */
public record MonthPartition(YearMonth month) {

    private static final DateTimeFormatter TABLE_SUFFIX = DateTimeFormatter.ofPattern("uuuu_MM");

    public static MonthPartition of(Instant instant) {
        return new MonthPartition(YearMonth.from(instant.atOffset(ZoneOffset.UTC)));
    }

    public MonthPartition next() {
        return new MonthPartition(month.plusMonths(1));
    }

    public String tableName() {
        return "audit_event_" + month.format(TABLE_SUFFIX);
    }

    /** First instant of the month, inclusive. */
    public Instant from() {
        return month.atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    /** First instant of the following month, exclusive. */
    public Instant to() {
        return next().from();
    }
}
