package by.bankagent.forecast.cashflow;

import java.time.LocalDate;
import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * How a regular series continues into the horizon.
 *
 * @param ended       the next payment is overdue beyond the grace period, so nothing is expected any more
 * @param occurrences expected payments within the horizon; empty for an ended series
 */
public record SeriesProjection(RegularSeries series, boolean ended, List<Occurrence> occurrences) {

    public SeriesProjection {
        occurrences = List.copyOf(occurrences);
    }

    /**
     * @param expectedDate day the rhythm falls on
     * @param debitDate    day the payment is counted on: today when the expected day has already passed
     * @param coveredBy    accepted document that already is this payment; the payment is then not counted twice
     */
    public record Occurrence(LocalDate expectedDate, LocalDate debitDate, @Nullable AcceptedDocument coveredBy) {

        public boolean isOverdue() {
            return expectedDate.isBefore(debitDate);
        }

        public boolean isCovered() {
            return coveredBy != null;
        }
    }
}
