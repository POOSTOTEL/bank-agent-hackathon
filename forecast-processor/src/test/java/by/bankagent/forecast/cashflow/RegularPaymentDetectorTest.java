package by.bankagent.forecast.cashflow;

import static by.bankagent.forecast.cashflow.TestData.LANDLORD;
import static by.bankagent.forecast.cashflow.TestData.RULES;
import static by.bankagent.forecast.cashflow.TestData.SUPPLIER;
import static by.bankagent.forecast.cashflow.TestData.TELECOM;
import static by.bankagent.forecast.cashflow.TestData.executed;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RegularPaymentDetectorTest {

    private static final LocalDate FIRST_DATE = LocalDate.parse("2026-08-10");

    private final RegularPaymentDetector detector = new RegularPaymentDetector(RULES);

    @Test
    void detectsMonthlyRhythmWithMedianAmount() {
        List<ExecutedPayment> payments = List.of(
                executed(1, "2026-09-02", "410.00", LANDLORD),
                executed(2, "2026-10-02", "400.00", LANDLORD),
                executed(3, "2026-11-02", "423.53", LANDLORD));

        List<RegularSeries> series = detector.detect(payments);

        assertThat(series).singleElement().satisfies(found -> {
            assertThat(found.rhythm()).isEqualTo(Rhythm.MONTHLY);
            assertThat(found.payments()).extracting(ExecutedPayment::documentId).containsExactly(1L, 2L, 3L);
            assertThat(found.typicalAmount()).isEqualTo(new BigDecimal("410.00"));
            assertThat(found.recipient()).isEqualTo(LANDLORD);
            assertThat(found.smallestAmount()).isEqualTo(new BigDecimal("400.00"));
            assertThat(found.largestAmount()).isEqualTo(new BigDecimal("423.53"));
        });
    }

    @Test
    void detectsWeeklyRhythm() {
        List<ExecutedPayment> payments = List.of(
                executed(1, "2026-11-09", "120.00", TELECOM),
                executed(2, "2026-11-16", "120.00", TELECOM),
                executed(3, "2026-11-23", "120.00", TELECOM));

        List<RegularSeries> series = detector.detect(payments);

        assertThat(series).singleElement().satisfies(found -> {
            assertThat(found.rhythm()).isEqualTo(Rhythm.WEEKLY);
            assertThat(found.payments()).hasSize(3);
            assertThat(found.typicalAmount()).isEqualTo(new BigDecimal("120.00"));
        });
    }

    @ParameterizedTest
    @CsvSource({"27, false", "28, true", "31, true", "32, false"})
    void acceptsMonthlyStepOnlyWithinConfiguredDays(int stepDays, boolean regular) {
        assertThat(detector.detect(paymentsWithStep(stepDays))).hasSize(regular ? 1 : 0);
    }

    @ParameterizedTest
    @CsvSource({"5, false", "6, true", "8, true", "9, false"})
    void acceptsWeeklyStepOnlyWithinTolerance(int stepDays, boolean regular) {
        assertThat(detector.detect(paymentsWithStep(stepDays))).hasSize(regular ? 1 : 0);
    }

    @ParameterizedTest
    @CsvSource({
        "850.00, 1150.00, true",
        "849.99, 1150.00, false",
        "850.00, 1150.01, false",
    })
    void acceptsAmountsDeviatingFromMedianByAtMostTolerance(String lowest, String highest, boolean regular) {
        List<ExecutedPayment> payments = List.of(
                executed(1, "2026-09-02", lowest, LANDLORD),
                executed(2, "2026-10-02", "1000.00", LANDLORD),
                executed(3, "2026-11-02", highest, LANDLORD));

        assertThat(detector.detect(payments)).hasSize(regular ? 1 : 0);
    }

    @Test
    void treatsTwoPaymentsAsNotRegular() {
        List<ExecutedPayment> payments = List.of(
                executed(1, "2026-10-02", "950.00", LANDLORD),
                executed(2, "2026-11-02", "950.00", LANDLORD));

        assertThat(detector.detect(payments)).isEmpty();
    }

    @Test
    void keepsOnlyRunAfterMissedMonth() {
        List<ExecutedPayment> payments = List.of(
                executed(1, "2026-06-02", "950.00", LANDLORD),
                executed(2, "2026-07-02", "950.00", LANDLORD),
                executed(3, "2026-09-02", "950.00", LANDLORD),
                executed(4, "2026-10-02", "950.00", LANDLORD),
                executed(5, "2026-11-02", "950.00", LANDLORD));

        List<RegularSeries> series = detector.detect(payments);

        assertThat(series).singleElement()
                .satisfies(found -> assertThat(found.payments())
                        .extracting(ExecutedPayment::documentId)
                        .containsExactly(3L, 4L, 5L));
    }

    @Test
    void findsNoRhythmWhenMonthWasMissedRecently() {
        List<ExecutedPayment> payments = List.of(
                executed(1, "2026-06-02", "950.00", LANDLORD),
                executed(2, "2026-07-02", "950.00", LANDLORD),
                executed(3, "2026-08-02", "950.00", LANDLORD),
                executed(4, "2026-10-02", "950.00", LANDLORD),
                executed(5, "2026-11-02", "950.00", LANDLORD));

        assertThat(detector.detect(payments)).isEmpty();
    }

    @Test
    void roundsMedianOfEvenRunHalfUpToKopecks() {
        List<ExecutedPayment> payments = List.of(
                executed(1, "2026-08-02", "100.05", LANDLORD),
                executed(2, "2026-09-02", "100.00", LANDLORD),
                executed(3, "2026-10-02", "100.02", LANDLORD),
                executed(4, "2026-11-02", "100.01", LANDLORD));

        List<RegularSeries> series = detector.detect(payments);

        assertThat(series).singleElement()
                .satisfies(found -> assertThat(found.typicalAmount()).isEqualTo(new BigDecimal("100.02")));
    }

    @Test
    void groupsPaymentsByUnpRegardlessOfNameAndInputOrder() {
        Recipient sameUnpOtherSpelling = new Recipient(LANDLORD.unp(), "Орбита, складской комплекс");
        List<ExecutedPayment> payments = List.of(
                executed(3, "2026-11-02", "950.00", sameUnpOtherSpelling),
                executed(10, "2026-10-20", "5000.00", SUPPLIER),
                executed(1, "2026-09-02", "950.00", LANDLORD),
                executed(2, "2026-10-02", "950.00", LANDLORD));

        List<RegularSeries> series = detector.detect(payments);

        assertThat(series).singleElement().satisfies(found -> {
            assertThat(found.payments()).extracting(ExecutedPayment::documentId).containsExactly(1L, 2L, 3L);
            assertThat(found.recipient()).isEqualTo(sameUnpOtherSpelling);
        });
    }

    @Test
    void groupsByNameWhenBankReturnedNoUnp() {
        List<ExecutedPayment> payments = List.of(
                executed(1, "2026-09-02", "950.00", new Recipient(null, "ООО Орбита")),
                executed(2, "2026-10-02", "950.00", new Recipient(" ", " ооо орбита ")),
                executed(3, "2026-11-02", "950.00", new Recipient(null, "ООО Орбита")));

        assertThat(detector.detect(payments)).hasSize(1);
    }

    @Test
    void ignoresPaymentsWithoutRecipient() {
        Recipient unknown = new Recipient(null, null);
        List<ExecutedPayment> payments = List.of(
                executed(1, "2026-09-02", "950.00", unknown),
                executed(2, "2026-10-02", "950.00", unknown),
                executed(3, "2026-11-02", "950.00", unknown));

        assertThat(detector.detect(payments)).isEmpty();
    }

    @Test
    void returnsSeriesInOrderOfFirstPayment() {
        List<ExecutedPayment> payments = List.of(
                executed(4, "2026-09-10", "45.00", TELECOM),
                executed(5, "2026-10-10", "45.00", TELECOM),
                executed(6, "2026-11-10", "45.00", TELECOM),
                executed(1, "2026-09-02", "950.00", LANDLORD),
                executed(2, "2026-10-02", "950.00", LANDLORD),
                executed(3, "2026-11-02", "950.00", LANDLORD));

        assertThat(detector.detect(payments)).extracting(RegularSeries::recipient).containsExactly(LANDLORD, TELECOM);
    }

    @Test
    void findsNothingInEmptyHistory() {
        assertThat(detector.detect(List.of())).isEmpty();
    }

    private static List<ExecutedPayment> paymentsWithStep(int stepDays) {
        return List.of(
                executed(1, FIRST_DATE.toString(), "300.00", LANDLORD),
                executed(2, FIRST_DATE.plusDays(stepDays).toString(), "300.00", LANDLORD),
                executed(3, FIRST_DATE.plusDays(2L * stepDays).toString(), "300.00", LANDLORD));
    }
}
