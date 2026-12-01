package by.bankagent.forecast.cashflow;

import static by.bankagent.forecast.cashflow.TestData.ACCOUNT;
import static by.bankagent.forecast.cashflow.TestData.CURRENCY;
import static by.bankagent.forecast.cashflow.TestData.LANDLORD;
import static by.bankagent.forecast.cashflow.TestData.RULES;
import static by.bankagent.forecast.cashflow.TestData.SECOND_ACCOUNT;
import static by.bankagent.forecast.cashflow.TestData.funds;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.contracts.common.ErrorCode;
import by.bankagent.contracts.forecast.ForecastErrorCode;
import by.bankagent.forecast.cashflow.BankDocument.State;
import by.bankagent.platform.error.ApiException;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class ForecastServiceTest {

    private static final long CLIENT_ID = 2000000032L;
    /** Still 30 November in UTC, already 1 December in Minsk. */
    private static final Instant NOW = Instant.parse("2026-11-30T21:30:00Z");
    private static final LocalDate TODAY = LocalDate.parse("2026-12-01");
    private static final ForecastProperties PROPERTIES =
            new ForecastProperties(ZoneId.of("Europe/Minsk"), CURRENCY, 6, 3, 366, 62, RULES);
    private static final ForecastQuery DEFAULT_QUERY = new ForecastQuery(null, null, null, List.of());

    private final FakeBank bank = new FakeBank();
    private final ForecastService service = new ForecastService(bank, PROPERTIES, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void forecastsToEndOfMonthInBankTimeZone() {
        bank.available.add(funds(ACCOUNT, "110.00"));

        ForecastReport report = service.forecast(CLIENT_ID, DEFAULT_QUERY);

        assertThat(report.calculatedAt()).isEqualTo(NOW);
        assertThat(report.today()).isEqualTo(TODAY);
        assertThat(report.horizonTo()).isEqualTo(LocalDate.parse("2026-12-31"));
        assertThat(report.currency()).isEqualTo(CURRENCY);
        assertThat(report.forecast().currentBalance()).isEqualTo(new BigDecimal("110.00"));
    }

    @Test
    void readsHistoryForConfiguredMonthsAndReportsShortHistoryBoundary() {
        bank.available.add(funds(ACCOUNT, "110.00"));

        ForecastReport report = service.forecast(CLIENT_ID, DEFAULT_QUERY);

        assertThat(bank.requestedClientIds).containsExactly(CLIENT_ID, CLIENT_ID);
        assertThat(bank.requestedHistoryFrom).isEqualTo(LocalDate.parse("2026-06-01"));
        assertThat(report.historyFrom()).isEqualTo(LocalDate.parse("2026-06-01"));
        assertThat(report.shortHistoryBoundary()).isEqualTo(LocalDate.parse("2026-09-01"));
    }

    @Test
    void forecastsFromAvailableBalancesAndNamesUnavailableOnes() {
        bank.available.add(funds(ACCOUNT, "110.00"));
        UnavailableFunds unavailable = new UnavailableFunds(SECOND_ACCOUNT, CommonErrorCode.BANK_TIMEOUT, "Банк не ответил");
        bank.unavailable.add(unavailable);

        ForecastReport report = service.forecast(CLIENT_ID, DEFAULT_QUERY);

        assertThat(report.funds()).containsExactly(funds(ACCOUNT, "110.00"));
        assertThat(report.unavailableFunds()).containsExactly(unavailable);
        assertThat(report.forecast().currentBalance()).isEqualTo(new BigDecimal("110.00"));
    }

    @Test
    void failsWithBankReasonWhenNoBalanceIsAvailable() {
        bank.unavailable.add(new UnavailableFunds(ACCOUNT, CommonErrorCode.BANK_TIMEOUT, "Банк не ответил"));
        bank.unavailable.add(new UnavailableFunds(SECOND_ACCOUNT, CommonErrorCode.BANK_UNAVAILABLE, "Банк недоступен"));

        assertFailsWith(CommonErrorCode.BANK_TIMEOUT, DEFAULT_QUERY);
    }

    @Test
    void failsWithBankReasonWhenRequestedAccountIsUnavailable() {
        bank.available.add(funds(ACCOUNT, "110.00"));
        bank.unavailable.add(new UnavailableFunds(SECOND_ACCOUNT, CommonErrorCode.BANK_UNAVAILABLE, "Банк недоступен"));

        assertFailsWith(CommonErrorCode.BANK_UNAVAILABLE, new ForecastQuery(null, null, SECOND_ACCOUNT, List.of()));
    }

    @Test
    void failsWhenRequestedAccountIsNotAmongClientAccounts() {
        bank.available.add(funds(ACCOUNT, "110.00"));

        assertFailsWith(CommonErrorCode.ACCOUNT_NOT_FOUND, new ForecastQuery(null, null, SECOND_ACCOUNT, List.of()));
    }

    @Test
    void limitsForecastToRequestedAccount() {
        bank.available.add(funds(ACCOUNT, "110.00"));
        bank.available.add(funds(SECOND_ACCOUNT, "95.00"));
        bank.unavailable.add(new UnavailableFunds("BY00UNAVAILABLE", CommonErrorCode.BANK_TIMEOUT, "Банк не ответил"));
        bank.documents.add(accepted(1, "50.00", ACCOUNT));
        bank.documents.add(accepted(2, "20.00", SECOND_ACCOUNT));

        ForecastReport report = service.forecast(CLIENT_ID, new ForecastQuery(null, null, SECOND_ACCOUNT, List.of()));

        assertThat(report.funds()).containsExactly(funds(SECOND_ACCOUNT, "95.00"));
        assertThat(report.unavailableFunds()).isEmpty();
        assertThat(report.forecast().outflows()).extracting(ExpectedOutflow::sourceDocumentIds).containsExactly(List.of(2L));
        assertThat(report.forecast().projectedBalance()).isEqualTo(new BigDecimal("75.00"));
    }

    @Test
    void leavesAccountsInOtherCurrencyOutOfBalance() {
        AccountFunds dollars = new AccountFunds(SECOND_ACCOUNT, "USD", new BigDecimal("500.00"));
        bank.available.add(funds(ACCOUNT, "110.00"));
        bank.available.add(dollars);

        ForecastReport report = service.forecast(CLIENT_ID, DEFAULT_QUERY);

        assertThat(report.funds()).containsExactly(funds(ACCOUNT, "110.00"));
        assertThat(report.otherCurrencyFunds()).containsExactly(dollars);
        assertThat(report.forecast().currentBalance()).isEqualTo(new BigDecimal("110.00"));
    }

    @Test
    void forecastsZeroBalanceForClientWithoutAccounts() {
        ForecastReport report = service.forecast(CLIENT_ID, DEFAULT_QUERY);

        assertThat(report.funds()).isEmpty();
        assertThat(report.forecast().currentBalance()).isEqualTo(new BigDecimal("0.00"));
        assertThat(report.forecast().enough()).isTrue();
    }

    @Test
    void countsPlannedDebitsOnHorizonBoundaries() {
        bank.available.add(funds(ACCOUNT, "110.00"));
        PlannedDebit today = new PlannedDebit(TODAY, new BigDecimal("0.01"), null, null);
        PlannedDebit lastDay = new PlannedDebit(LocalDate.parse("2026-12-08"), new BigDecimal("10.00"), null, null);
        ForecastQuery query = new ForecastQuery(7, null, null, List.of(today, lastDay));

        ForecastReport report = service.forecast(CLIENT_ID, query);

        assertThat(report.horizonTo()).isEqualTo(LocalDate.parse("2026-12-08"));
        assertThat(report.plannedDebits()).containsExactly(today, lastDay);
        assertThat(report.forecast().totalOutflow()).isEqualTo(new BigDecimal("10.01"));
    }

    @Test
    void rejectsPlannedDebitWithNonPositiveOrOverPreciseAmount() {
        assertFailsWith(ForecastErrorCode.PLANNED_PAYMENT_INVALID, planned("0", null));
        assertFailsWith(ForecastErrorCode.PLANNED_PAYMENT_INVALID, planned("-5.00", null));
        assertFailsWith(ForecastErrorCode.PLANNED_PAYMENT_INVALID, planned("10.001", null));
    }

    @Test
    void acceptsPlannedAmountWithInsignificantExtraZeros() {
        bank.available.add(funds(ACCOUNT, "110.00"));

        ForecastReport report = service.forecast(CLIENT_ID, planned("10.5000", null));

        assertThat(report.forecast().totalOutflow()).isEqualTo(new BigDecimal("10.50"));
    }

    @Test
    void rejectsPlannedDebitDatedOutsideHorizonNamingItsBounds() {
        assertFailsWith(ForecastErrorCode.PLANNED_PAYMENT_INVALID, planned("10.00", "2026-11-30"));

        assertThatThrownBy(() -> service.forecast(CLIENT_ID, planned("10.00", "2027-01-01")))
                .isInstanceOfSatisfying(ApiException.class, exception -> {
                    assertThat(exception.errorCode()).isEqualTo(ForecastErrorCode.PLANNED_PAYMENT_INVALID);
                    assertThat(exception.messageArguments()).containsExactly("01.12.2026", "31.12.2026");
                });
    }

    @Test
    void rejectsInvalidRequestBeforeCallingBank() {
        assertFailsWith(ForecastErrorCode.FORECAST_HORIZON_INVALID, new ForecastQuery(7, TODAY, null, List.of()));
        assertFailsWith(ForecastErrorCode.PLANNED_PAYMENT_INVALID, planned("0", null));

        assertThat(bank.requestedClientIds).isEmpty();
    }

    private void assertFailsWith(ErrorCode expected, ForecastQuery query) {
        assertThatThrownBy(() -> service.forecast(CLIENT_ID, query))
                .isInstanceOfSatisfying(ApiException.class, exception ->
                        assertThat(exception.errorCode()).isEqualTo(expected));
    }

    private static ForecastQuery planned(String amount, @Nullable String date) {
        PlannedDebit debit = new PlannedDebit(date == null ? null : LocalDate.parse(date), new BigDecimal(amount), null, null);
        return new ForecastQuery(null, null, null, List.of(debit));
    }

    private static BankDocument accepted(long id, String amount, String payerAccount) {
        return new BankDocument(
                id, State.ACCEPTED, null, TODAY, null, new BigDecimal(amount), CURRENCY, payerAccount, LANDLORD, null);
    }

    private static final class FakeBank implements BankDataSource {

        private final List<AccountFunds> available = new ArrayList<>();
        private final List<UnavailableFunds> unavailable = new ArrayList<>();
        private final List<BankDocument> documents = new ArrayList<>();
        private final List<Long> requestedClientIds = new ArrayList<>();
        private @Nullable LocalDate requestedHistoryFrom;

        @Override
        public ClientFunds funds(long clientId) {
            requestedClientIds.add(clientId);
            return new ClientFunds(available, unavailable);
        }

        @Override
        public List<BankDocument> documentsSince(long clientId, LocalDate from) {
            requestedClientIds.add(clientId);
            requestedHistoryFrom = from;
            return documents;
        }
    }
}
