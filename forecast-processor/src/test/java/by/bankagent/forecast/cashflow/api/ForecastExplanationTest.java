package by.bankagent.forecast.cashflow.api;

import static by.bankagent.forecast.cashflow.TestData.ACCOUNT;
import static by.bankagent.forecast.cashflow.TestData.CURRENCY;
import static by.bankagent.forecast.cashflow.TestData.LANDLORD;
import static by.bankagent.forecast.cashflow.TestData.RULES;
import static by.bankagent.forecast.cashflow.TestData.SECOND_ACCOUNT;
import static by.bankagent.forecast.cashflow.TestData.SUPPLIER;
import static by.bankagent.forecast.cashflow.TestData.TELECOM;
import static by.bankagent.forecast.cashflow.TestData.accepted;
import static by.bankagent.forecast.cashflow.TestData.executed;
import static by.bankagent.forecast.cashflow.TestData.funds;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import by.bankagent.contracts.common.Assumption;
import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.contracts.common.DataGap;
import by.bankagent.contracts.common.Fact;
import by.bankagent.contracts.common.SourceRef;
import by.bankagent.contracts.common.SourceType;
import by.bankagent.forecast.cashflow.AcceptedDocument;
import by.bankagent.forecast.cashflow.AccountFunds;
import by.bankagent.forecast.cashflow.CashFlowForecaster;
import by.bankagent.forecast.cashflow.ExecutedPayment;
import by.bankagent.forecast.cashflow.ForecastInput;
import by.bankagent.forecast.cashflow.ForecastReport;
import by.bankagent.forecast.cashflow.PaymentHistory;
import by.bankagent.forecast.cashflow.PlannedDebit;
import by.bankagent.forecast.cashflow.Recipient;
import by.bankagent.forecast.cashflow.UnavailableFunds;
import org.junit.jupiter.api.Test;

class ForecastExplanationTest {

    private static final LocalDate TODAY = LocalDate.parse("2026-12-01");
    private static final LocalDate HISTORY_FROM = LocalDate.parse("2026-06-01");
    private static final LocalDate SHORT_HISTORY_BOUNDARY = LocalDate.parse("2026-09-01");
    private static final DataGap NO_INFLOWS = new DataGap(
            "Банк не отдаёт поступления на счета.",
            "Поступления не учтены: фактический остаток может оказаться выше прогнозного.");
    private static final String RHYTHM_CAVEAT = "Дата может сдвинуться, сумма - отличаться, платёж может не повториться.";
    private static final List<ExecutedPayment> RENT = List.of(
            executed(1, "2026-08-02", "950.00", LANDLORD),
            executed(2, "2026-09-02", "950.00", LANDLORD),
            executed(3, "2026-10-02", "950.00", LANDLORD),
            executed(4, "2026-11-02", "950.00", LANDLORD));

    @Test
    void statesBalancesWithTheirSources() {
        Scenario scenario = new Scenario();
        scenario.funds = List.of(funds(ACCOUNT, "110.00"), funds(SECOND_ACCOUNT, "95.00"));

        List<Fact> facts = scenario.explanation().facts();

        assertThat(facts).containsExactly(
                new Fact("Остаток на счёте " + ACCOUNT + ": 110.00 BYN.", List.of(SourceRef.accountBalance(ACCOUNT))),
                new Fact(
                        "Остаток на счёте " + SECOND_ACCOUNT + ": 95.00 BYN.",
                        List.of(SourceRef.accountBalance(SECOND_ACCOUNT))),
                new Fact(
                        "Сумма остатков по счетам (2): 205.00 BYN.",
                        List.of(SourceRef.accountBalance(ACCOUNT), SourceRef.accountBalance(SECOND_ACCOUNT))));
    }

    @Test
    void statesHistoryRegularSeriesAndAcceptedDocumentWithDocumentSources() {
        Scenario scenario = new Scenario();
        scenario.executed = RENT;
        scenario.accepted = List.of(accepted(20, "2026-12-01", "920.40", SUPPLIER));

        List<Fact> facts = scenario.explanation().facts();

        assertThat(facts).containsExactly(
                new Fact("Остаток на счёте " + ACCOUNT + ": 5000.00 BYN.", List.of(SourceRef.accountBalance(ACCOUNT))),
                new Fact(
                        "Исполненные платежи с 02.08.2026 по 02.11.2026: количество - 4, сумма - 3800.00 BYN.",
                        List.of(new SourceRef(
                                SourceType.PAYMENT_DOCUMENT, "GET /api/v1/clients/{id}/documents", null, null))),
                new Fact(
                        "Получатель «ООО Складской комплекс Орбита»: платежи идут с шагом около месяца, "
                                + "подряд - 4 (с 02.08.2026 по 02.11.2026), сумма каждого - 950.00 BYN.",
                        List.of(
                                SourceRef.paymentDocument(1, "IFT000001"),
                                SourceRef.paymentDocument(2, "IFT000002"),
                                SourceRef.paymentDocument(3, "IFT000003"),
                                SourceRef.paymentDocument(4, "IFT000004"))),
                new Fact(
                        "Документ 20 в статусе «Принят банком»: 920.40 BYN, получатель «ООО Дзета», сумма ещё не списана.",
                        List.of(SourceRef.paymentDocument(20, null))));
    }

    @Test
    void statesAmountRangeOfSeriesWithVaryingAmountsAndWeeklyStep() {
        Scenario scenario = new Scenario();
        scenario.executed = List.of(
                executed(1, "2026-11-10", "45.99", TELECOM),
                executed(2, "2026-11-17", "43.70", TELECOM),
                executed(3, "2026-11-24", "43.92", TELECOM));

        List<Fact> facts = scenario.explanation().facts();

        assertThat(facts).extracting(Fact::text).contains(
                "Получатель «ООО Телеком Сфера»: платежи идут с шагом около недели, подряд - 3 "
                        + "(с 10.11.2026 по 24.11.2026), суммы от 43.70 BYN до 45.99 BYN, медиана - 43.92 BYN.");
    }

    @Test
    void turnsEveryExpectationIntoSeparateAssumptionWithBasisAndCaveat() {
        Scenario scenario = new Scenario();
        scenario.executed = RENT;
        scenario.accepted = List.of(accepted(20, "2026-11-28", "920.40", SUPPLIER));
        scenario.planned = List.of(
                new PlannedDebit(LocalDate.parse("2026-12-10"), new BigDecimal("1500.00"), " поставщику ", null),
                new PlannedDebit(null, new BigDecimal("200.00"), null, null));

        List<Assumption> assumptions = scenario.explanation().assumptions();

        assertThat(assumptions).containsExactly(
                new Assumption(
                        "Платёж получателю «ООО Складской комплекс Орбита» повторится 02.12.2026 на 950.00 BYN.",
                        "Платежей подряд с шагом около месяца - 4, последний - 02.11.2026; сумма - медиана этих платежей.",
                        RHYTHM_CAVEAT),
                new Assumption(
                        "Документ 20 на 920.40 BYN будет списан 01.12.2026.",
                        "Документ в статусе «Принят банком».",
                        "Банк может отклонить документ, например при нехватке средств; тогда списания не будет."),
                new Assumption(
                        "Запланированный платёж на 1500.00 BYN («поставщику») будет выполнен 10.12.2026.",
                        "Сумма и дата указаны в запросе.",
                        "Платёж ещё не создан в банке, реквизиты не проверялись."),
                new Assumption(
                        "Запланированный платёж на 200.00 BYN будет выполнен 01.12.2026.",
                        "Сумма указана в запросе; дата не названа - принят сегодняшний день.",
                        "Платёж ещё не создан в банке, реквизиты не проверялись."),
                new Assumption(
                        "Других списаний до 31.12.2026 включительно не будет.",
                        "Учтены только регулярные платежи, документы, принятые банком, и платежи из запроса.",
                        "Разовые платежи предсказать по истории нельзя."));
    }

    @Test
    void listsAllDatesOfRepeatedPaymentInOneAssumption() {
        Scenario scenario = new Scenario();
        scenario.executed = RENT;
        scenario.horizonTo = LocalDate.parse("2027-01-31");

        List<Assumption> assumptions = scenario.explanation().assumptions();

        assertThat(assumptions).first().isEqualTo(new Assumption(
                "Платежи получателю «ООО Складской комплекс Орбита» повторятся 02.12.2026, 02.01.2027; "
                        + "сумма каждого - 950.00 BYN.",
                "Платежей подряд с шагом около месяца - 4, последний - 02.11.2026; сумма - медиана этих платежей.",
                RHYTHM_CAVEAT));
    }

    @Test
    void explainsRegularPaymentAlreadyAcceptedByBank() {
        Scenario scenario = new Scenario();
        scenario.executed = RENT;
        scenario.accepted = List.of(accepted(20, "2026-12-01", "950.00", LANDLORD));

        List<Assumption> assumptions = scenario.explanation().assumptions();

        assertThat(assumptions).first().isEqualTo(new Assumption(
                "Документ 20, принятый банком, - это очередной регулярный платёж получателю "
                        + "«ООО Складской комплекс Орбита»; второй раз он не учтён.",
                "Тот же получатель, дата близка к ожидаемой (02.12.2026), сумма близка к обычной (950.00 BYN).",
                "Если это отдельный платёж, списания в прогнозе занижены на 950.00 BYN."));
        assertThat(assumptions).extracting(Assumption::text).noneMatch(text -> text.contains("повторится"));
    }

    @Test
    void explainsOverduePaymentCountedToday() {
        Scenario scenario = new Scenario();
        scenario.executed = List.of(
                executed(1, "2026-08-29", "950.00", new Recipient("200000117", null)),
                executed(2, "2026-09-29", "950.00", new Recipient("200000117", null)),
                executed(3, "2026-10-29", "950.00", new Recipient("200000117", null)));
        scenario.horizonTo = LocalDate.parse("2026-12-10");

        List<Assumption> assumptions = scenario.explanation().assumptions();

        assertThat(assumptions).first().isEqualTo(new Assumption(
                "Платёж получателю с УНП 200000117 ожидался 29.11.2026 и ещё не списан: "
                        + "учтён сегодняшним днём (01.12.2026) на 950.00 BYN.",
                "Платежей подряд с шагом около месяца - 3, последний - 29.10.2026; сумма - медиана этих платежей.",
                "Платёж мог быть отменён или уйдёт позже; сумма может отличаться."));
    }

    @Test
    void explainsSeriesThatIsNoLongerExpected() {
        Scenario scenario = new Scenario();
        scenario.executed = List.of(
                executed(1, "2026-07-20", "950.00", LANDLORD),
                executed(2, "2026-08-20", "950.00", LANDLORD),
                executed(3, "2026-09-20", "950.00", LANDLORD));

        List<Assumption> assumptions = scenario.explanation().assumptions();

        assertThat(assumptions).first().isEqualTo(new Assumption(
                "Регулярный платёж получателю «ООО Складской комплекс Орбита» больше не ожидается.",
                "Очередной платёж ожидался 20.10.2026 и не найден ни среди исполненных, ни среди принятых банком.",
                "Если платёж лишь задерживается, списания в прогнозе занижены на 950.00 BYN."));
        assertThat(assumptions).hasSize(2);
    }

    @Test
    void alwaysNamesMissingInflows() {
        Scenario scenario = new Scenario();
        scenario.executed = RENT;

        assertThat(scenario.explanation().gaps()).containsExactly(NO_INFLOWS);
    }

    @Test
    void namesEmptyHistoryAsGap() {
        Scenario scenario = new Scenario();

        assertThat(scenario.explanation().gaps()).containsExactly(
                NO_INFLOWS,
                new DataGap(
                        "С 01.06.2026 нет ни одного исполненного платежа.",
                        "Регулярные списания определить не по чему: в прогнозе только документы, принятые банком, "
                                + "и платежи из запроса."));
    }

    @Test
    void namesHistoryShorterThanBoundaryAsGap() {
        Scenario shortHistory = new Scenario();
        shortHistory.executed = List.of(executed(1, "2026-09-02", "950.00", LANDLORD));
        Scenario longEnoughHistory = new Scenario();
        longEnoughHistory.executed = List.of(executed(1, "2026-09-01", "950.00", LANDLORD));

        assertThat(shortHistory.explanation().gaps()).containsExactly(
                NO_INFLOWS,
                new DataGap(
                        "История платежей начинается 02.09.2026: она короче периода с 01.09.2026, нужного для "
                                + "уверенного поиска регулярных списаний.",
                        "Регулярные платежи могли остаться невыявленными: ожидаемые списания могут быть занижены."));
        assertThat(longEnoughHistory.explanation().gaps()).containsExactly(NO_INFLOWS);
    }

    @Test
    void namesUnavailableAndForeignCurrencyAccountsAsGaps() {
        Scenario scenario = new Scenario();
        scenario.executed = RENT;
        scenario.unavailable =
                List.of(new UnavailableFunds(SECOND_ACCOUNT, CommonErrorCode.BANK_TIMEOUT, "Банк не ответил вовремя."));
        scenario.otherCurrencyFunds = List.of(new AccountFunds("BY00USD", "USD", new BigDecimal("500.00")));

        assertThat(scenario.explanation().gaps()).containsExactly(
                NO_INFLOWS,
                new DataGap(
                        "Остаток на счёте " + SECOND_ACCOUNT + " недоступен: Банк не ответил вовремя.",
                        "Остаток этого счёта не вошёл в расчёт: прогнозный остаток может быть занижен."),
                new DataGap(
                        "Счёт BY00USD ведётся в валюте USD.",
                        "Его остаток не вошёл в прогноз в BYN: курсы валют не применяются."));
    }

    @Test
    void namesClientWithoutAccountsAsGap() {
        Scenario scenario = new Scenario();
        scenario.funds = List.of();
        scenario.executed = RENT;

        assertThat(scenario.explanation().gaps()).containsExactly(
                NO_INFLOWS,
                new DataGap("Банк не вернул ни одного счёта клиента.", "Текущий остаток принят равным нулю."));
    }

    @Test
    void namesUnusableDocumentsAsGaps() {
        Scenario scenario = new Scenario();
        scenario.executed = RENT;
        scenario.acceptedWithoutAmount = List.of(21L);
        scenario.otherCurrencyCount = 2;

        assertThat(scenario.explanation().gaps()).containsExactly(
                NO_INFLOWS,
                new DataGap(
                        "Документов в валюте, отличной от BYN: 2.",
                        "Они не учтены ни в истории, ни в ожидаемых списаниях: курсы валют не применяются."),
                new DataGap(
                        "У документа 21 в статусе «Принят банком» нет суммы.",
                        "Списание по нему не учтено: ожидаемые списания могут быть занижены."));
    }

    /** A forecast computed by the real forecaster, so the explanation is checked against real projections. */
    private static final class Scenario {

        private LocalDate horizonTo = LocalDate.parse("2026-12-31");
        private List<AccountFunds> funds = List.of(funds(ACCOUNT, "5000.00"));
        private List<AccountFunds> otherCurrencyFunds = List.of();
        private List<UnavailableFunds> unavailable = List.of();
        private List<ExecutedPayment> executed = List.of();
        private List<AcceptedDocument> accepted = List.of();
        private List<Long> acceptedWithoutAmount = List.of();
        private int otherCurrencyCount;
        private List<PlannedDebit> planned = List.of();

        private ForecastExplanation explanation() {
            ForecastInput input = new ForecastInput(TODAY, horizonTo, funds, executed, accepted, planned);
            return new ForecastExplanation(new ForecastReport(
                    Instant.parse("2026-12-01T09:00:00Z"),
                    TODAY,
                    horizonTo,
                    HISTORY_FROM,
                    SHORT_HISTORY_BOUNDARY,
                    CURRENCY,
                    funds,
                    otherCurrencyFunds,
                    unavailable,
                    new PaymentHistory(executed, accepted, acceptedWithoutAmount, otherCurrencyCount),
                    planned,
                    new CashFlowForecaster(RULES, 62).forecast(input)));
        }
    }
}
