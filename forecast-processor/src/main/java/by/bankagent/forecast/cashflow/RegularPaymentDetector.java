package by.bankagent.forecast.cashflow;

import java.math.BigDecimal;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Finds recipients paid in a monthly or weekly rhythm. Only the latest unbroken run counts:
 * a rhythm that broke recently says nothing about the next payment.
 */
final class RegularPaymentDetector {

    private static final Comparator<ExecutedPayment> CHRONOLOGICAL =
            Comparator.comparing(ExecutedPayment::date).thenComparingLong(ExecutedPayment::documentId);
    private static final BigDecimal TWO = BigDecimal.valueOf(2);

    private final RegularityRules rules;

    RegularPaymentDetector(RegularityRules rules) {
        this.rules = rules;
    }

    /** Series in the order their recipients first appear in the history. */
    List<RegularSeries> detect(List<ExecutedPayment> payments) {
        Map<String, List<ExecutedPayment>> byRecipient = new LinkedHashMap<>();
        payments.stream().sorted(CHRONOLOGICAL).forEach(payment -> payment.recipient().identity()
                .ifPresent(identity -> byRecipient.computeIfAbsent(identity, key -> new ArrayList<>()).add(payment)));
        return byRecipient.values().stream()
                .map(this::seriesOf)
                .flatMap(Optional::stream)
                .toList();
    }

    private Optional<RegularSeries> seriesOf(List<ExecutedPayment> chronological) {
        for (Rhythm rhythm : Rhythm.values()) {
            List<ExecutedPayment> run = latestRun(chronological, rhythm);
            if (run.size() < rules.minOccurrences()) {
                continue;
            }
            BigDecimal typicalAmount = median(run);
            if (run.stream().allMatch(payment -> rules.isCloseAmount(payment.amount(), typicalAmount))) {
                return Optional.of(new RegularSeries(rhythm, run, typicalAmount));
            }
        }
        return Optional.empty();
    }

    private List<ExecutedPayment> latestRun(List<ExecutedPayment> chronological, Rhythm rhythm) {
        int start = chronological.size() - 1;
        while (start > 0 && rules.isStepOf(rhythm, daysBetween(chronological.get(start - 1), chronological.get(start)))) {
            start--;
        }
        return chronological.subList(start, chronological.size());
    }

    private static long daysBetween(ExecutedPayment earlier, ExecutedPayment later) {
        return ChronoUnit.DAYS.between(earlier.date(), later.date());
    }

    private static BigDecimal median(List<ExecutedPayment> payments) {
        List<BigDecimal> amounts = payments.stream().map(ExecutedPayment::amount).sorted().toList();
        int middle = amounts.size() / 2;
        if (amounts.size() % 2 == 1) {
            return amounts.get(middle);
        }
        return amounts.get(middle - 1).add(amounts.get(middle)).divide(TWO, Kopecks.SCALE, Kopecks.ROUNDING);
    }
}
