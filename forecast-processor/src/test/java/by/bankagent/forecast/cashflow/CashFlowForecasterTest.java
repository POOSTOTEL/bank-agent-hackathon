package by.bankagent.forecast.cashflow;

import static by.bankagent.forecast.cashflow.TestData.ACCOUNT;
import static by.bankagent.forecast.cashflow.TestData.LANDLORD;
import static by.bankagent.forecast.cashflow.TestData.RULES;
import static by.bankagent.forecast.cashflow.TestData.SECOND_ACCOUNT;
import static by.bankagent.forecast.cashflow.TestData.SUPPLIER;
import static by.bankagent.forecast.cashflow.TestData.TELECOM;
import static by.bankagent.forecast.cashflow.TestData.accepted;
import static by.bankagent.forecast.cashflow.TestData.executed;
import static by.bankagent.forecast.cashflow.TestData.funds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import by.bankagent.contracts.forecast.ExpectedDebitBasis;
import by.bankagent.contracts.forecast.ForecastConfidence;
import by.bankagent.contracts.forecast.ForecastGranularity;
import by.bankagent.forecast.cashflow.SeriesProjection.Occurrence;
import org.junit.jupiter.api.Test;

class CashFlowForecasterTest {

    private static final LocalDate TODAY = LocalDate.parse("2026-12-01");
    private static final LocalDate END_OF_MONTH = LocalDate.parse("2026-12-31");
    private static final int DAILY_LINE_MAX_DAYS = 62;
    private static final List<ExecutedPayment> MONTHLY_RENT = List.of(
            executed(1, "2026-09-02", "950.00", LANDLORD),
            executed(2, "2026-10-02", "950.00", LANDLORD),
            executed(3, "2026-11-02", "950.00", LANDLORD));

    private final CashFlowForecaster forecaster = new CashFlowForecaster(RULES, DAILY_LINE_MAX_DAYS);

    @Test
    void subtractsRegularPaymentFromBalance() {
        ForecastInput input = input(END_OF_MONTH, "2000.00", MONTHLY_RENT, List.of(), List.of());

        CashFlowForecast forecast = forecaster.forecast(input);

        assertThat(forecast.currentBalance()).isEqualTo(new BigDecimal("2000.00"));
        assertThat(forecast.outflows()).containsExactly(new ExpectedOutflow(
                LocalDate.parse("2026-12-02"),
                new BigDecimal("950.00"),
                ACCOUNT,
                LANDLORD,
                "Оплата по договору, документ 3",
                ExpectedDebitBasis.REGULAR_PAYMENT,
                ForecastConfidence.HIGH,
                List.of(1L, 2L, 3L)));
        assertThat(forecast.totalOutflow()).isEqualTo(new BigDecimal("950.00"));
        assertThat(forecast.projectedBalance()).isEqualTo(new BigDecimal("1050.00"));
        assertThat(forecast.enough()).isTrue();
        assertThat(forecast.shortfall()).isEqualTo(new BigDecimal("0.00"));
    }

    @Test
    void repeatsRegularPaymentForEveryRhythmDayInHorizon() {
        ForecastInput input = input(LocalDate.parse("2027-02-02"), "5000.00", MONTHLY_RENT, List.of(), List.of());

        CashFlowForecast forecast = forecaster.forecast(input);

        assertThat(forecast.outflows()).extracting(ExpectedOutflow::date).containsExactly(
                LocalDate.parse("2026-12-02"), LocalDate.parse("2027-01-02"), LocalDate.parse("2027-02-02"));
        assertThat(forecast.totalOutflow()).isEqualTo(new BigDecimal("2850.00"));
        assertThat(forecast.projectedBalance()).isEqualTo(new BigDecimal("2150.00"));
    }

    @Test
    void usesMedianAmountAndMediumConfidenceWhenAmountsVary() {
        List<ExecutedPayment> telecom = List.of(
                executed(1, "2026-09-14", "45.99", TELECOM),
                executed(2, "2026-10-15", "43.70", TELECOM),
                executed(3, "2026-11-15", "43.92", TELECOM));

        CashFlowForecast forecast = forecaster.forecast(input(END_OF_MONTH, "100.00", telecom, List.of(), List.of()));

        assertThat(forecast.outflows()).singleElement().satisfies(outflow -> {
            assertThat(outflow.amount()).isEqualTo(new BigDecimal("43.92"));
            assertThat(outflow.confidence()).isEqualTo(ForecastConfidence.MEDIUM);
            assertThat(outflow.date()).isEqualTo(LocalDate.parse("2026-12-15"));
        });
        assertThat(forecast.projectedBalance()).isEqualTo(new BigDecimal("56.08"));
    }

    @Test
    void keepsBalanceWhenHorizonHasNoDebits() {
        ForecastInput input = input(TODAY, "2000.00", MONTHLY_RENT, List.of(), List.of());

        CashFlowForecast forecast = forecaster.forecast(input);

        assertThat(forecast.outflows()).isEmpty();
        assertThat(forecast.totalOutflow()).isEqualTo(new BigDecimal("0.00"));
        assertThat(forecast.projectedBalance()).isEqualTo(new BigDecimal("2000.00"));
        assertThat(forecast.enough()).isTrue();
        assertThat(forecast.shortfall()).isEqualTo(new BigDecimal("0.00"));
        assertThat(forecast.balanceLine()).containsExactly(new BalanceSnapshot(TODAY, new BigDecimal("2000.00")));
        assertThat(forecast.regularSeries()).singleElement().satisfies(projection -> {
            assertThat(projection.ended()).isFalse();
            assertThat(projection.occurrences()).isEmpty();
        });
    }

    @Test
    void treatsBalanceSpentExactlyToZeroAsEnough() {
        ForecastInput input = input(END_OF_MONTH, "950.00", MONTHLY_RENT, List.of(), List.of());

        CashFlowForecast forecast = forecaster.forecast(input);

        assertThat(forecast.projectedBalance()).isEqualTo(new BigDecimal("0.00"));
        assertThat(forecast.enough()).isTrue();
        assertThat(forecast.shortfall()).isEqualTo(new BigDecimal("0.00"));
    }

    @Test
    void reportsShortfallOfOneKopeck() {
        ForecastInput input = input(END_OF_MONTH, "949.99", MONTHLY_RENT, List.of(), List.of());

        CashFlowForecast forecast = forecaster.forecast(input);

        assertThat(forecast.projectedBalance()).isEqualTo(new BigDecimal("-0.01"));
        assertThat(forecast.enough()).isFalse();
        assertThat(forecast.shortfall()).isEqualTo(new BigDecimal("0.01"));
    }

    @Test
    void countsAcceptedDocumentOnTodayWithHighConfidence() {
        AcceptedDocument document = accepted(20, "2026-11-28", "920.40", SUPPLIER);

        CashFlowForecast forecast = forecaster.forecast(input(END_OF_MONTH, "18.00", List.of(), List.of(document), List.of()));

        assertThat(forecast.outflows()).containsExactly(new ExpectedOutflow(
                TODAY,
                new BigDecimal("920.40"),
                ACCOUNT,
                SUPPLIER,
                "Оплата по счёту, документ 20",
                ExpectedDebitBasis.ACCEPTED_DOCUMENT,
                ForecastConfidence.HIGH,
                List.of(20L)));
        assertThat(forecast.enough()).isFalse();
        assertThat(forecast.shortfall()).isEqualTo(new BigDecimal("902.40"));
    }

    @Test
    void countsAcceptedDocumentListedTwiceOnce() {
        AcceptedDocument document = accepted(20, "2026-12-01", "920.40", SUPPLIER);

        CashFlowForecast forecast =
                forecaster.forecast(input(END_OF_MONTH, "5000.00", List.of(), List.of(document, document), List.of()));

        assertThat(forecast.outflows()).hasSize(1);
        assertThat(forecast.totalOutflow()).isEqualTo(new BigDecimal("920.40"));
    }

    @Test
    void countsRegularPaymentAlreadyAcceptedByBankOnce() {
        AcceptedDocument rentForDecember = accepted(20, "2026-12-01", "950.00", LANDLORD);
        ForecastInput input =
                input(LocalDate.parse("2027-01-31"), "5000.00", MONTHLY_RENT, List.of(rentForDecember), List.of());

        CashFlowForecast forecast = forecaster.forecast(input);

        assertThat(forecast.outflows()).extracting(ExpectedOutflow::date, ExpectedOutflow::basis).containsExactly(
                tuple(TODAY, ExpectedDebitBasis.ACCEPTED_DOCUMENT),
                tuple(LocalDate.parse("2027-01-02"), ExpectedDebitBasis.REGULAR_PAYMENT));
        assertThat(forecast.totalOutflow()).isEqualTo(new BigDecimal("1900.00"));
        assertThat(forecast.regularSeries()).singleElement()
                .satisfies(projection -> assertThat(projection.occurrences()).containsExactly(
                        new Occurrence(LocalDate.parse("2026-12-02"), LocalDate.parse("2026-12-02"), rentForDecember),
                        new Occurrence(LocalDate.parse("2027-01-02"), LocalDate.parse("2027-01-02"), null)));
    }

    @Test
    void countsOneAcceptedDocumentAgainstOneRegularPaymentOnly() {
        AcceptedDocument rentForDecember = accepted(20, "2026-12-01", "950.00", LANDLORD);
        List<ExecutedPayment> weekly = List.of(
                executed(1, "2026-11-10", "950.00", LANDLORD),
                executed(2, "2026-11-17", "950.00", LANDLORD),
                executed(3, "2026-11-24", "950.00", LANDLORD));
        ForecastInput input = input(LocalDate.parse("2026-12-08"), "5000.00", weekly, List.of(rentForDecember), List.of());

        CashFlowForecast forecast = forecaster.forecast(input);

        assertThat(forecast.outflows()).extracting(ExpectedOutflow::date, ExpectedOutflow::basis).containsExactly(
                tuple(TODAY, ExpectedDebitBasis.ACCEPTED_DOCUMENT),
                tuple(LocalDate.parse("2026-12-08"), ExpectedDebitBasis.REGULAR_PAYMENT));
    }

    @Test
    void countsAcceptedDocumentSeparatelyWhenItIsNotTheRegularPayment() {
        AcceptedDocument otherAmount = accepted(20, "2026-12-01", "1092.51", LANDLORD);
        AcceptedDocument otherDay = accepted(21, "2026-12-06", "950.00", LANDLORD);
        AcceptedDocument otherRecipient = accepted(22, "2026-12-02", "950.00", SUPPLIER);
        ForecastInput input =
                input(END_OF_MONTH, "9000.00", MONTHLY_RENT, List.of(otherAmount, otherDay, otherRecipient), List.of());

        CashFlowForecast forecast = forecaster.forecast(input);

        assertThat(forecast.outflows()).extracting(ExpectedOutflow::basis).containsExactlyInAnyOrder(
                ExpectedDebitBasis.REGULAR_PAYMENT,
                ExpectedDebitBasis.ACCEPTED_DOCUMENT,
                ExpectedDebitBasis.ACCEPTED_DOCUMENT,
                ExpectedDebitBasis.ACCEPTED_DOCUMENT);
        assertThat(forecast.totalOutflow()).isEqualTo(new BigDecimal("3942.51"));
    }

    @Test
    void treatsAcceptedDocumentWithinDateAndAmountToleranceAsTheRegularPayment() {
        AcceptedDocument lateAndDearer = accepted(20, "2026-12-05", "1092.50", LANDLORD);
        ForecastInput input = input(END_OF_MONTH, "9000.00", MONTHLY_RENT, List.of(lateAndDearer), List.of());

        CashFlowForecast forecast = forecaster.forecast(input);

        assertThat(forecast.outflows()).extracting(ExpectedOutflow::basis)
                .containsExactly(ExpectedDebitBasis.ACCEPTED_DOCUMENT);
        assertThat(forecast.totalOutflow()).isEqualTo(new BigDecimal("1092.50"));
    }

    @Test
    void leavesOutAcceptedDocumentDatedAfterHorizon() {
        AcceptedDocument nextYear = accepted(20, "2027-01-01", "920.40", SUPPLIER);
        AcceptedDocument lastDay = accepted(21, "2026-12-31", "100.00", SUPPLIER);

        CashFlowForecast forecast =
                forecaster.forecast(input(END_OF_MONTH, "5000.00", List.of(), List.of(nextYear, lastDay), List.of()));

        assertThat(forecast.outflows()).extracting(ExpectedOutflow::sourceDocumentIds).containsExactly(List.of(21L));
        assertThat(forecast.outflows().getFirst().date()).isEqualTo(END_OF_MONTH);
    }

    @Test
    void countsAcceptedDocumentWithoutDateOnToday() {
        AcceptedDocument undated = accepted(20, null, "920.40", SUPPLIER);

        CashFlowForecast forecast = forecaster.forecast(input(TODAY, "5000.00", List.of(), List.of(undated), List.of()));

        assertThat(forecast.outflows()).singleElement()
                .satisfies(outflow -> assertThat(outflow.date()).isEqualTo(TODAY));
    }

    @Test
    void forecastsFromBalanceAloneWhenHistoryIsEmpty() {
        ForecastInput input = input(END_OF_MONTH, "11040.00", List.of(), List.of(), List.of());

        CashFlowForecast forecast = forecaster.forecast(input);

        assertThat(forecast.regularSeries()).isEmpty();
        assertThat(forecast.outflows()).isEmpty();
        assertThat(forecast.projectedBalance()).isEqualTo(new BigDecimal("11040.00"));
        assertThat(forecast.enough()).isTrue();
    }

    @Test
    void countsOverduePaymentWithinGraceOnTodayWithLowConfidence() {
        List<ExecutedPayment> rentDueThreeDaysAgo = List.of(
                executed(1, "2026-08-28", "950.00", LANDLORD),
                executed(2, "2026-09-28", "950.00", LANDLORD),
                executed(3, "2026-10-28", "950.00", LANDLORD));

        CashFlowForecast forecast =
                forecaster.forecast(input(END_OF_MONTH, "5000.00", rentDueThreeDaysAgo, List.of(), List.of()));

        assertThat(forecast.outflows()).extracting(ExpectedOutflow::date, ExpectedOutflow::confidence).containsExactly(
                tuple(TODAY, ForecastConfidence.LOW),
                tuple(LocalDate.parse("2026-12-28"), ForecastConfidence.HIGH));
        assertThat(forecast.regularSeries().getFirst().occurrences().getFirst())
                .isEqualTo(new Occurrence(LocalDate.parse("2026-11-28"), TODAY, null));
    }

    @Test
    void stopsExpectingSeriesOverdueBeyondGrace() {
        List<ExecutedPayment> rentDueFourDaysAgo = List.of(
                executed(1, "2026-08-27", "950.00", LANDLORD),
                executed(2, "2026-09-27", "950.00", LANDLORD),
                executed(3, "2026-10-27", "950.00", LANDLORD));

        CashFlowForecast forecast =
                forecaster.forecast(input(END_OF_MONTH, "5000.00", rentDueFourDaysAgo, List.of(), List.of()));

        assertThat(forecast.outflows()).isEmpty();
        assertThat(forecast.regularSeries()).singleElement().satisfies(projection -> {
            assertThat(projection.ended()).isTrue();
            assertThat(projection.occurrences()).isEmpty();
        });
    }

    @Test
    void keepsOverdueSeriesWhosePaymentIsAcceptedByBank() {
        List<ExecutedPayment> rentDueFourDaysAgo = List.of(
                executed(1, "2026-08-27", "950.00", LANDLORD),
                executed(2, "2026-09-27", "950.00", LANDLORD),
                executed(3, "2026-10-27", "950.00", LANDLORD));
        AcceptedDocument stuckRent = accepted(20, "2026-11-27", "950.00", LANDLORD);

        CashFlowForecast forecast =
                forecaster.forecast(input(END_OF_MONTH, "5000.00", rentDueFourDaysAgo, List.of(stuckRent), List.of()));

        assertThat(forecast.outflows()).extracting(ExpectedOutflow::date, ExpectedOutflow::basis).containsExactly(
                tuple(TODAY, ExpectedDebitBasis.ACCEPTED_DOCUMENT),
                tuple(LocalDate.parse("2026-12-27"), ExpectedDebitBasis.REGULAR_PAYMENT));
    }

    @Test
    void countsPlannedDebitsOnTheirDayOrToday() {
        PlannedDebit dated = new PlannedDebit(LocalDate.parse("2026-12-10"), new BigDecimal("1500"), "поставщику", null);
        PlannedDebit undated = new PlannedDebit(null, new BigDecimal("200.5"), null, SECOND_ACCOUNT);

        CashFlowForecast forecast =
                forecaster.forecast(input(END_OF_MONTH, "1700.00", List.of(), List.of(), List.of(dated, undated)));

        assertThat(forecast.outflows()).containsExactly(
                new ExpectedOutflow(
                        TODAY,
                        new BigDecimal("200.50"),
                        SECOND_ACCOUNT,
                        null,
                        null,
                        ExpectedDebitBasis.PLANNED_BY_USER,
                        ForecastConfidence.MEDIUM,
                        List.of()),
                new ExpectedOutflow(
                        LocalDate.parse("2026-12-10"),
                        new BigDecimal("1500.00"),
                        null,
                        null,
                        "поставщику",
                        ExpectedDebitBasis.PLANNED_BY_USER,
                        ForecastConfidence.HIGH,
                        List.of()));
        assertThat(forecast.projectedBalance()).isEqualTo(new BigDecimal("-0.50"));
        assertThat(forecast.shortfall()).isEqualTo(new BigDecimal("0.50"));
    }

    @Test
    void ordersDebitsOfOneDayRegularThenAcceptedThenPlanned() {
        List<ExecutedPayment> rentDueToday = List.of(
                executed(1, "2026-09-01", "950.00", LANDLORD),
                executed(2, "2026-10-01", "950.00", LANDLORD),
                executed(3, "2026-11-01", "950.00", LANDLORD));
        PlannedDebit planned = new PlannedDebit(null, new BigDecimal("10.00"), null, null);
        AcceptedDocument document = accepted(20, "2026-12-01", "20.00", SUPPLIER);

        CashFlowForecast forecast = forecaster.forecast(
                input(END_OF_MONTH, "5000.00", rentDueToday, List.of(document), List.of(planned)));

        assertThat(forecast.outflows()).extracting(ExpectedOutflow::basis).containsExactly(
                ExpectedDebitBasis.REGULAR_PAYMENT,
                ExpectedDebitBasis.ACCEPTED_DOCUMENT,
                ExpectedDebitBasis.PLANNED_BY_USER);
    }

    @Test
    void sumsBalancesOfAllAccounts() {
        ForecastInput input = new ForecastInput(
                TODAY,
                END_OF_MONTH,
                List.of(funds(ACCOUNT, "110.00"), funds(SECOND_ACCOUNT, "95.005")),
                List.of(),
                List.of(),
                List.of());

        CashFlowForecast forecast = forecaster.forecast(input);

        assertThat(forecast.currentBalance()).isEqualTo(new BigDecimal("205.01"));
    }

    @Test
    void drawsDailyBalanceLineAtEndOfEachDay() {
        PlannedDebit planned = new PlannedDebit(LocalDate.parse("2026-12-03"), new BigDecimal("300.00"), null, null);
        ForecastInput input = input(LocalDate.parse("2026-12-04"), "2000.00", MONTHLY_RENT, List.of(), List.of(planned));

        CashFlowForecast forecast = forecaster.forecast(input);

        assertThat(forecast.granularity()).isEqualTo(ForecastGranularity.DAY);
        assertThat(forecast.balanceLine()).containsExactly(
                new BalanceSnapshot(LocalDate.parse("2026-12-01"), new BigDecimal("2000.00")),
                new BalanceSnapshot(LocalDate.parse("2026-12-02"), new BigDecimal("1050.00")),
                new BalanceSnapshot(LocalDate.parse("2026-12-03"), new BigDecimal("750.00")),
                new BalanceSnapshot(LocalDate.parse("2026-12-04"), new BigDecimal("750.00")));
    }

    @Test
    void drawsDailyLineUpToConfiguredHorizonLength() {
        LocalDate lastDailyHorizon = TODAY.plusDays(DAILY_LINE_MAX_DAYS - 1L);

        CashFlowForecast forecast = forecaster.forecast(input(lastDailyHorizon, "1.00", List.of(), List.of(), List.of()));

        assertThat(forecast.granularity()).isEqualTo(ForecastGranularity.DAY);
        assertThat(forecast.balanceLine()).hasSize(DAILY_LINE_MAX_DAYS);
        assertThat(forecast.balanceLine().getLast().date()).isEqualTo(lastDailyHorizon);
    }

    @Test
    void drawsMonthlyBalanceLineForLongHorizon() {
        ForecastInput input = input(LocalDate.parse("2027-02-10"), "5000.00", MONTHLY_RENT, List.of(), List.of());

        CashFlowForecast forecast = forecaster.forecast(input);

        assertThat(forecast.granularity()).isEqualTo(ForecastGranularity.MONTH);
        assertThat(forecast.balanceLine()).containsExactly(
                new BalanceSnapshot(LocalDate.parse("2026-12-31"), new BigDecimal("4050.00")),
                new BalanceSnapshot(LocalDate.parse("2027-01-31"), new BigDecimal("3100.00")),
                new BalanceSnapshot(LocalDate.parse("2027-02-10"), new BigDecimal("2150.00")));
    }

    private static ForecastInput input(
            LocalDate horizonTo,
            String balance,
            List<ExecutedPayment> executed,
            List<AcceptedDocument> accepted,
            List<PlannedDebit> planned) {
        return new ForecastInput(TODAY, horizonTo, List.of(funds(ACCOUNT, balance)), executed, accepted, planned);
    }
}
