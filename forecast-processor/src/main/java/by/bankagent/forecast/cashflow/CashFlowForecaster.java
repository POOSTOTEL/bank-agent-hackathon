package by.bankagent.forecast.cashflow;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import by.bankagent.contracts.forecast.ExpectedDebitBasis;
import by.bankagent.contracts.forecast.ForecastConfidence;
import by.bankagent.contracts.forecast.ForecastGranularity;
import by.bankagent.forecast.cashflow.SeriesProjection.Occurrence;

/**
 * Computes the forecast: current balance minus every debit expected within the horizon. Inflows are
 * unknown to the bank API, so the balance only goes down and the deficit is the one at the end of the horizon.
 */
public final class CashFlowForecaster {

    private static final Comparator<ExpectedOutflow> BY_DATE_THEN_BASIS =
            Comparator.comparing(ExpectedOutflow::date).thenComparing(ExpectedOutflow::basis);

    private final RegularityRules rules;
    private final RegularPaymentDetector detector;
    private final int dailyLineMaxDays;

    /**
     * @param dailyLineMaxDays longest horizon drawn day by day; a longer one gets a point per month
     */
    public CashFlowForecaster(RegularityRules rules, int dailyLineMaxDays) {
        this.rules = rules;
        this.detector = new RegularPaymentDetector(rules);
        this.dailyLineMaxDays = dailyLineMaxDays;
    }

    public CashFlowForecast forecast(ForecastInput input) {
        List<AcceptedDocument> acceptedDocuments = distinctDocuments(input.acceptedDocuments());
        List<SeriesProjection> projections = projectSeries(input, acceptedDocuments);

        List<ExpectedOutflow> outflows = Stream.of(
                        regularOutflows(projections),
                        acceptedOutflows(acceptedDocuments, input),
                        plannedOutflows(input))
                .flatMap(List::stream)
                .sorted(BY_DATE_THEN_BASIS)
                .toList();

        BigDecimal currentBalance = Kopecks.sum(input.funds().stream().map(AccountFunds::balance).toList());
        BigDecimal totalOutflow = Kopecks.sum(outflows.stream().map(ExpectedOutflow::amount).toList());
        BigDecimal projectedBalance = currentBalance.subtract(totalOutflow);
        boolean enough = projectedBalance.signum() >= 0;
        ForecastGranularity granularity = granularity(input);
        return new CashFlowForecast(
                currentBalance,
                outflows,
                totalOutflow,
                projectedBalance,
                enough,
                enough ? Kopecks.ZERO : projectedBalance.negate(),
                granularity,
                balanceLine(input, granularity, currentBalance, outflows),
                projections);
    }

    private static List<AcceptedDocument> distinctDocuments(List<AcceptedDocument> documents) {
        Set<Long> seen = new HashSet<>();
        return documents.stream().filter(document -> seen.add(document.documentId())).toList();
    }

    private List<SeriesProjection> projectSeries(ForecastInput input, List<AcceptedDocument> acceptedDocuments) {
        Set<Long> claimedDocumentIds = new HashSet<>();
        return detector.detect(input.executedPayments()).stream()
                .map(series -> project(series, input, acceptedDocuments, claimedDocumentIds))
                .toList();
    }

    private SeriesProjection project(
            RegularSeries series,
            ForecastInput input,
            List<AcceptedDocument> acceptedDocuments,
            Set<Long> claimedDocumentIds) {
        LocalDate latestTolerated = input.today().minusDays(rules.overdueGraceDays());
        List<Occurrence> occurrences = new ArrayList<>();
        for (LocalDate expectedDate : series.expectedDates(input.horizonTo())) {
            Optional<AcceptedDocument> covering =
                    coveringDocument(series, expectedDate, input.today(), acceptedDocuments, claimedDocumentIds);
            if (covering.isPresent()) {
                claimedDocumentIds.add(covering.get().documentId());
                occurrences.add(new Occurrence(expectedDate, expectedDate, covering.get()));
            } else if (expectedDate.isBefore(latestTolerated)) {
                return new SeriesProjection(series, true, List.of());
            } else {
                occurrences.add(new Occurrence(expectedDate, later(expectedDate, input.today()), null));
            }
        }
        return new SeriesProjection(series, false, occurrences);
    }

    /** An accepted document to the same recipient, near the expected day and amount, is that regular payment. */
    private Optional<AcceptedDocument> coveringDocument(
            RegularSeries series,
            LocalDate expectedDate,
            LocalDate today,
            List<AcceptedDocument> acceptedDocuments,
            Set<Long> claimedDocumentIds) {
        int toleranceDays = rules.dateToleranceDays(series.rhythm());
        return acceptedDocuments.stream()
                .filter(document -> !claimedDocumentIds.contains(document.documentId()))
                .filter(document -> document.recipient().isSameCounterparty(series.recipient()))
                .filter(document -> rules.isCloseAmount(document.amount(), series.typicalAmount()))
                .filter(document -> Math.abs(ChronoUnit.DAYS.between(expectedDate, documentDate(document, today)))
                        <= toleranceDays)
                .findFirst();
    }

    private static List<ExpectedOutflow> regularOutflows(List<SeriesProjection> projections) {
        return projections.stream()
                .flatMap(projection -> projection.occurrences().stream()
                        .filter(occurrence -> !occurrence.isCovered())
                        .map(occurrence -> regularOutflow(projection.series(), occurrence)))
                .toList();
    }

    private static ExpectedOutflow regularOutflow(RegularSeries series, Occurrence occurrence) {
        ExecutedPayment lastPayment = series.lastPayment();
        return new ExpectedOutflow(
                occurrence.debitDate(),
                series.typicalAmount(),
                lastPayment.payerAccount(),
                series.recipient(),
                lastPayment.purpose(),
                ExpectedDebitBasis.REGULAR_PAYMENT,
                regularConfidence(series, occurrence),
                series.payments().stream().map(ExecutedPayment::documentId).toList());
    }

    private static ForecastConfidence regularConfidence(RegularSeries series, Occurrence occurrence) {
        if (occurrence.isOverdue()) {
            return ForecastConfidence.LOW;
        }
        return series.hasFixedAmount() ? ForecastConfidence.HIGH : ForecastConfidence.MEDIUM;
    }

    /** A document dated beyond the horizon is not debited within it; one dated in the past is debited today. */
    private static List<ExpectedOutflow> acceptedOutflows(List<AcceptedDocument> documents, ForecastInput input) {
        return documents.stream()
                .filter(document -> !documentDate(document, input.today()).isAfter(input.horizonTo()))
                .map(document -> new ExpectedOutflow(
                        later(documentDate(document, input.today()), input.today()),
                        document.amount(),
                        document.payerAccount(),
                        document.recipient(),
                        document.purpose(),
                        ExpectedDebitBasis.ACCEPTED_DOCUMENT,
                        ForecastConfidence.HIGH,
                        List.of(document.documentId())))
                .toList();
    }

    private static List<ExpectedOutflow> plannedOutflows(ForecastInput input) {
        return input.plannedDebits().stream()
                .map(planned -> new ExpectedOutflow(
                        planned.date() == null ? input.today() : planned.date(),
                        Kopecks.round(planned.amount()),
                        planned.account(),
                        null,
                        planned.description(),
                        ExpectedDebitBasis.PLANNED_BY_USER,
                        planned.date() == null ? ForecastConfidence.MEDIUM : ForecastConfidence.HIGH,
                        List.of()))
                .toList();
    }

    private ForecastGranularity granularity(ForecastInput input) {
        long horizonDays = ChronoUnit.DAYS.between(input.today(), input.horizonTo()) + 1;
        return horizonDays <= dailyLineMaxDays ? ForecastGranularity.DAY : ForecastGranularity.MONTH;
    }

    private static List<BalanceSnapshot> balanceLine(
            ForecastInput input,
            ForecastGranularity granularity,
            BigDecimal currentBalance,
            List<ExpectedOutflow> outflows) {
        Stream<LocalDate> points = switch (granularity) {
            case DAY -> input.today().datesUntil(input.horizonTo().plusDays(1));
            case MONTH -> monthEnds(input.today(), input.horizonTo());
        };
        return points.map(date -> new BalanceSnapshot(date, currentBalance.subtract(debitedBy(date, outflows)))).toList();
    }

    private static Stream<LocalDate> monthEnds(LocalDate from, LocalDate to) {
        YearMonth lastMonth = YearMonth.from(to);
        return Stream.iterate(YearMonth.from(from), month -> !month.isAfter(lastMonth), month -> month.plusMonths(1))
                .map(month -> earlier(month.atEndOfMonth(), to));
    }

    private static BigDecimal debitedBy(LocalDate date, List<ExpectedOutflow> outflows) {
        return Kopecks.sum(outflows.stream()
                .filter(outflow -> !outflow.date().isAfter(date))
                .map(ExpectedOutflow::amount)
                .toList());
    }

    private static LocalDate documentDate(AcceptedDocument document, LocalDate today) {
        return document.documentDate() == null ? today : document.documentDate();
    }

    private static LocalDate later(LocalDate first, LocalDate second) {
        return first.isAfter(second) ? first : second;
    }

    private static LocalDate earlier(LocalDate first, LocalDate second) {
        return first.isBefore(second) ? first : second;
    }
}
