package by.bankagent.payment.search;

import static by.bankagent.payment.support.Bank.ALFA;
import static by.bankagent.payment.support.Bank.BETA;
import static by.bankagent.payment.support.Bank.CLIENT;
import static by.bankagent.payment.support.PaymentFixture.payment;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import by.bankagent.contracts.bankadapter.Payment;
import by.bankagent.contracts.bankadapter.PaymentList;
import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.common.SourceRef;
import by.bankagent.contracts.common.SuggestionType;
import by.bankagent.contracts.payment.CurrencyPaymentSummary;
import by.bankagent.contracts.payment.PaymentSummaryCoverage;
import by.bankagent.contracts.payment.PaymentSummaryFilters;
import by.bankagent.contracts.payment.PaymentSummaryRequest;
import by.bankagent.contracts.payment.PaymentSummaryResponse;
import by.bankagent.contracts.retrieval.CounterpartyAccount;
import by.bankagent.contracts.retrieval.CounterpartyCandidate;
import by.bankagent.contracts.retrieval.MatchMethod;
import by.bankagent.contracts.retrieval.ResolveCounterpartyResponse;
import by.bankagent.payment.text.UserTexts;
import by.bankagent.platform.error.ApiException;
import org.junit.jupiter.api.Test;

/** The summary of {@link PaymentSearch} with the neighbours replaced by in-memory answers. */
class PaymentSummaryTest {

    private static final LocalDate NOV_1 = LocalDate.of(2026, 11, 1);
    private static final LocalDate NOV_30 = LocalDate.of(2026, 11, 30);
    private static final CounterpartyCandidate ALFA_CANDIDATE = new CounterpartyCandidate(ALFA.name(), ALFA.unp(),
            ALFA.counterpartyId(), null,
            List.of(new CounterpartyAccount(ALFA.account(), ALFA.counterpartyId(), ALFA.bankName(), ALFA.bankBic())),
            0.9, List.of(MatchMethod.TRIGRAM));

    private final List<Payment> documents = new ArrayList<>();
    private ResolveCounterpartyResponse resolution =
            new ResolveCounterpartyResponse("", List.of(), List.of(), false, false);
    private int historyReads;

    private final UserTexts texts = new UserTexts();
    private final PaymentSearch search = new PaymentSearch(
            clientId -> {
                historyReads++;
                return new PaymentList(documents);
            },
            (clientId, request) -> resolution,
            new EmptyResultSuggestions(texts), new SearchProperties(20, 3, 10000), texts);

    @Test
    void howMuchDidIPayAlfaLastMonthCountsEveryExecutedPaymentNotAPage() {
        for (int index = 1; index <= 150; index++) {
            documents.add(payment(index).to(ALFA).on(NOV_1.plusDays(index % 30)).amount(index + ".05").build());
        }
        documents.add(payment(1001).to(ALFA).on(NOV_30).amount("999.00").status(PaymentStatus.REJECTED).build());
        documents.add(payment(1002).to(ALFA).on(NOV_30).amount("999.00").status(PaymentStatus.ACCEPTED).build());
        documents.add(payment(1003).to(ALFA).on(LocalDate.of(2026, 10, 31)).amount("999.00").build());
        documents.add(payment(1004).to(BETA).on(NOV_30).amount("999.00").build());
        resolution = new ResolveCounterpartyResponse("Альфе", List.of(ALFA_CANDIDATE), List.of(), false, false);

        PaymentSummaryResponse summary = search.summarize(CLIENT,
                new PaymentSummaryRequest(" Альфе ", NOV_1, NOV_30, null, null, null, null));

        assertThat(summary.currencies()).containsExactly(new CurrencyPaymentSummary(
                "BYN", 150, Money.parse("11332.50"), Money.parse("75.55")));
        assertThat(summary.filters()).isEqualTo(new PaymentSummaryFilters(ALFA.unp(), ALFA.name(), NOV_1, NOV_30,
                null, null, null, List.of(PaymentStatus.EXECUTED)));
        assertThat(summary.coverage()).isEqualTo(new PaymentSummaryCoverage(true, 154, 150, 150, 0, 10000));
        assertThat(summary.sources()).containsExactly(SourceRef.paymentDocumentList());
        assertThat(summary.suggestions()).isEmpty();
    }

    @Test
    void emptySetOffersAWiderPeriod() {
        documents.add(payment(1).on(LocalDate.of(2026, 9, 5)).build());

        PaymentSummaryResponse summary = search.summarize(CLIENT,
                new PaymentSummaryRequest(null, NOV_1, NOV_30, null, null, null, null));

        assertThat(summary.currencies()).isEmpty();
        assertThat(summary.coverage()).isEqualTo(new PaymentSummaryCoverage(true, 1, 0, 0, 0, 10000));
        assertThat(summary.suggestions()).extracting(suggestion -> suggestion.type())
                .containsExactly(SuggestionType.WIDEN_PERIOD);
    }

    @Test
    void explicitStatusesReplaceTheExecutedDefault() {
        documents.add(payment(1).amount("100.00").build());
        documents.add(payment(2).amount("200.00").status(PaymentStatus.REJECTED).build());

        PaymentSummaryResponse summary = search.summarize(CLIENT, new PaymentSummaryRequest(
                null, null, null, null, null, null, List.of(PaymentStatus.REJECTED, PaymentStatus.REJECTED)));

        assertThat(summary.currencies()).containsExactly(
                new CurrencyPaymentSummary("BYN", 1, Money.parse("200.00"), Money.parse("200.00")));
        assertThat(summary.filters().statuses()).containsExactly(PaymentStatus.REJECTED);
    }

    @Test
    void unknownCounterpartyGivesNoTotalsWithoutReadingTheHistory() {
        resolution = new ResolveCounterpartyResponse("Зета", List.of(), List.of(), false, false);

        PaymentSummaryResponse summary = search.summarize(CLIENT,
                new PaymentSummaryRequest("Зета", null, null, null, null, null, null));

        assertThat(summary.currencies()).isEmpty();
        assertThat(summary.coverage().matched()).isZero();
        assertThat(summary.suggestions()).extracting(suggestion -> suggestion.type())
                .containsExactly(SuggestionType.RELAX_FILTERS);
        assertThat(historyReads).isZero();
    }

    @Test
    void reversedBoundsAreRejected() {
        assertThatThrownBy(() -> search.summarize(CLIENT,
                new PaymentSummaryRequest(null, NOV_30, NOV_1, null, null, null, null)))
                .isInstanceOfSatisfying(ApiException.class,
                        failure -> assertThat(failure.errorCode()).isEqualTo(CommonErrorCode.VALIDATION_FAILED));
        assertThatThrownBy(() -> search.summarize(CLIENT, new PaymentSummaryRequest(
                null, null, null, Money.parse("10.00"), Money.parse("5.00"), null, null)))
                .isInstanceOf(ApiException.class);
    }
}
