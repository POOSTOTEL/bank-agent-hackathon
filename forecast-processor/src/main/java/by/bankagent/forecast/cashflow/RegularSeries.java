package by.bankagent.forecast.cashflow;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Payments to one recipient that follow a rhythm.
 *
 * @param payments      the latest unbroken run of the rhythm, oldest first
 * @param typicalAmount median amount of the run
 */
public record RegularSeries(Rhythm rhythm, List<ExecutedPayment> payments, BigDecimal typicalAmount) {

    public RegularSeries {
        payments = List.copyOf(payments);
        if (payments.isEmpty()) {
            throw new IllegalArgumentException("A regular series needs at least one payment");
        }
    }

    public ExecutedPayment firstPayment() {
        return payments.getFirst();
    }

    public ExecutedPayment lastPayment() {
        return payments.getLast();
    }

    public Recipient recipient() {
        return lastPayment().recipient();
    }

    public BigDecimal smallestAmount() {
        return amounts().min(Comparator.naturalOrder()).orElseThrow();
    }

    public BigDecimal largestAmount() {
        return amounts().max(Comparator.naturalOrder()).orElseThrow();
    }

    boolean hasFixedAmount() {
        return smallestAmount().compareTo(largestAmount()) == 0;
    }

    /** Day the rhythm falls on next after the last payment; it may already be in the past. */
    public LocalDate nextExpectedDate() {
        return expectedDate(0);
    }

    /** Days the rhythm falls on after the last payment, up to {@code until} inclusive. */
    List<LocalDate> expectedDates(LocalDate until) {
        return Stream.iterate(0, index -> index + 1)
                .map(this::expectedDate)
                .takeWhile(date -> !date.isAfter(until))
                .toList();
    }

    private LocalDate expectedDate(int index) {
        LocalDate lastDate = lastPayment().date();
        return switch (rhythm) {
            case WEEKLY -> lastDate.plusWeeks(index + 1L);
            case MONTHLY -> {
                int anchorDay = anchorDayOfMonth();
                YearMonth nextMonth = YearMonth.from(nearestAnchoredDate(lastDate.plusMonths(1), anchorDay));
                yield onAnchorDay(nextMonth.plusMonths(index), anchorDay);
            }
        };
    }

    /**
     * The usual day of the month: the upper median, because a payment due on the 31st lands earlier
     * in a shorter month and must not pull the following ones back.
     */
    private int anchorDayOfMonth() {
        List<Integer> days = payments.stream().map(payment -> payment.date().getDayOfMonth()).sorted().toList();
        return days.get(days.size() / 2);
    }

    /**
     * The last payment may have slipped across a month boundary (due on the 1st, paid on the 30th),
     * so the next month is chosen by the anchored day closest to "a month after the last payment".
     */
    private static LocalDate nearestAnchoredDate(LocalDate target, int anchorDay) {
        YearMonth month = YearMonth.from(target);
        return Stream.of(month.minusMonths(1), month, month.plusMonths(1))
                .map(candidate -> onAnchorDay(candidate, anchorDay))
                .min(Comparator.comparingLong(date -> Math.abs(ChronoUnit.DAYS.between(target, date))))
                .orElseThrow();
    }

    private static LocalDate onAnchorDay(YearMonth month, int anchorDay) {
        return month.atDay(Math.min(anchorDay, month.lengthOfMonth()));
    }

    private Stream<BigDecimal> amounts() {
        return payments.stream().map(ExecutedPayment::amount);
    }
}
