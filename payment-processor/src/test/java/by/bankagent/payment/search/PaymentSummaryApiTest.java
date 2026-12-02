package by.bankagent.payment.search;

import static by.bankagent.payment.support.Bank.ALFA;
import static by.bankagent.payment.support.Bank.BETA;
import static by.bankagent.payment.support.Bank.CLIENT;
import static by.bankagent.payment.support.PaymentFixture.payment;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import by.bankagent.contracts.bankadapter.Counterparty;
import by.bankagent.contracts.bankadapter.Payment;
import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.contracts.payment.PaymentSummaryRequest;
import by.bankagent.contracts.retrieval.CounterpartyAccount;
import by.bankagent.contracts.retrieval.CounterpartyCandidate;
import by.bankagent.contracts.retrieval.MatchMethod;
import by.bankagent.contracts.retrieval.ResolveCounterpartyResponse;
import by.bankagent.payment.support.ServiceTest;
import org.junit.jupiter.api.Test;

/** «Сколько я заплатил Альфе за прошлый месяц?» and its edge cases, against the fake bank-adapter. */
class PaymentSummaryApiTest extends ServiceTest {

    private static final LocalDate NOV_1 = LocalDate.of(2026, 11, 1);
    private static final LocalDate NOV_30 = LocalDate.of(2026, 11, 30);

    @Test
    void sumsEveryExecutedPaymentToTheCounterpartyOverMoreThanOnePage() throws Exception {
        List<Payment> documents = new ArrayList<>();
        BigDecimal expected = BigDecimal.ZERO;
        for (int index = 1; index <= 150; index++) {
            String amount = index + ".05";
            documents.add(payment(index).to(ALFA).on(NOV_1.plusDays(index % 30)).amount(amount).build());
            expected = expected.add(new BigDecimal(amount));
        }
        documents.add(payment(1001).to(ALFA).on(NOV_30).amount("999.00").status(PaymentStatus.REJECTED).build());
        documents.add(payment(1002).to(ALFA).on(NOV_30).amount("999.00").status(PaymentStatus.ACCEPTED).build());
        documents.add(payment(1003).to(ALFA).on(LocalDate.of(2026, 10, 31)).amount("999.00").build());
        documents.add(payment(1004).to(BETA).on(NOV_30).amount("999.00").build());
        bank.hasPayments(CLIENT, documents.toArray(Payment[]::new));
        bank.resolves(CLIENT, new ResolveCounterpartyResponse("Альфе", List.of(candidate(ALFA)), List.of(), false, false));

        api.summarize(CLIENT, new PaymentSummaryRequest("Альфе", NOV_1, NOV_30, null, null, null, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currencies", hasSize(1)))
                .andExpect(jsonPath("$.currencies[0].currency").value("BYN"))
                .andExpect(jsonPath("$.currencies[0].count").value(150))
                .andExpect(jsonPath("$.currencies[0].total").value(expected.toPlainString()))
                .andExpect(jsonPath("$.currencies[0].total").value("11332.50"))
                .andExpect(jsonPath("$.currencies[0].average").value("75.55"))
                .andExpect(jsonPath("$.filters.counterpartyUnp").value(ALFA.unp()))
                .andExpect(jsonPath("$.filters.counterpartyName").value(ALFA.name()))
                .andExpect(jsonPath("$.filters.dateFrom").value("2026-11-01"))
                .andExpect(jsonPath("$.filters.dateTo").value("2026-11-30"))
                .andExpect(jsonPath("$.filters.statuses").value(contains("EXECUTED")))
                .andExpect(jsonPath("$.coverage.complete").value(true))
                .andExpect(jsonPath("$.coverage.documentsRead").value(154))
                .andExpect(jsonPath("$.coverage.matched").value(150))
                .andExpect(jsonPath("$.coverage.summarized").value(150))
                .andExpect(jsonPath("$.coverage.withoutAmount").value(0))
                .andExpect(jsonPath("$.coverage.limit").value(10000))
                .andExpect(jsonPath("$.sources", hasSize(1)))
                .andExpect(jsonPath("$.sources[0].type").value("PAYMENT_DOCUMENT"))
                .andExpect(jsonPath("$.sources[0].api").value("GET /api/v1/clients/{id}/documents"))
                .andExpect(jsonPath("$.sources[0].entityId").doesNotExist())
                .andExpect(jsonPath("$.suggestions").value(empty()));
    }

    @Test
    void emptySetHasNoTotalsAndOffersWhatTheClientDoesHave() throws Exception {
        bank.hasPayments(CLIENT, payment(1).on(LocalDate.of(2026, 9, 5)).build());

        api.summarize(CLIENT, new PaymentSummaryRequest(null, NOV_1, NOV_30, null, null, null, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currencies").value(empty()))
                .andExpect(jsonPath("$.coverage.complete").value(true))
                .andExpect(jsonPath("$.coverage.matched").value(0))
                .andExpect(jsonPath("$.coverage.documentsRead").value(1))
                .andExpect(jsonPath("$.suggestions[0].type").value("WIDEN_PERIOD"))
                .andExpect(jsonPath("$.suggestions[0].dateFrom").value("2026-09-05"));
    }

    @Test
    void currenciesAreNeverAddedTogether() throws Exception {
        bank.hasPayments(CLIENT,
                payment(1).amount("100.00").currency("USD").build(),
                payment(2).amount("300.00").currency("USD").build(),
                payment(3).amount("1500.00").build(),
                payment(4).amount("50.25").currency("EUR").build());

        api.summarize(CLIENT, new PaymentSummaryRequest(null, null, null, null, null, null, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currencies[*].currency").value(contains("BYN", "EUR", "USD")))
                .andExpect(jsonPath("$.currencies[*].count").value(contains(1, 1, 2)))
                .andExpect(jsonPath("$.currencies[*].total").value(contains("1500.00", "50.25", "400.00")))
                .andExpect(jsonPath("$.currencies[*].average").value(contains("1500.00", "50.25", "200.00")))
                .andExpect(jsonPath("$.filters.dateFrom").doesNotExist());
    }

    @Test
    void countsOnlyExecutedPaymentsUnlessOtherStatusesAreAsked() throws Exception {
        bank.hasPayments(CLIENT,
                payment(1).amount("100.00").build(),
                payment(2).amount("200.00").status(PaymentStatus.REJECTED).build(),
                payment(3).amount("400.00").status(PaymentStatus.ACCEPTED).build(),
                payment(4).amount("800.00").build());

        api.summarize(CLIENT, new PaymentSummaryRequest(null, null, null, null, null, null, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currencies[0].count").value(2))
                .andExpect(jsonPath("$.currencies[0].total").value("900.00"))
                .andExpect(jsonPath("$.filters.statuses").value(contains("EXECUTED")));
        api.summarize(CLIENT, new PaymentSummaryRequest(null, null, null, null, null, null,
                        List.of(PaymentStatus.REJECTED)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currencies[0].count").value(1))
                .andExpect(jsonPath("$.currencies[0].total").value("200.00"))
                .andExpect(jsonPath("$.filters.statuses").value(contains("REJECTED")));
    }

    @Test
    void unknownCounterpartyGivesNoTotalsAndSaysSo() throws Exception {
        bank.hasPayments(CLIENT, payment(1).build());
        bank.resolves(CLIENT, new ResolveCounterpartyResponse("Зета", List.of(), List.of(), false, false));

        api.summarize(CLIENT, new PaymentSummaryRequest("Зета", null, null, null, null, null, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currencies").value(empty()))
                .andExpect(jsonPath("$.coverage.matched").value(0))
                .andExpect(jsonPath("$.suggestions[0].type").value("RELAX_FILTERS"));
    }

    @Test
    void periodThatEndsBeforeItStartsIsRejected() throws Exception {
        api.summarize(CLIENT, new PaymentSummaryRequest(null, NOV_30, NOV_1, null, null, null, null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value(CommonErrorCode.VALIDATION_FAILED.code()))
                .andExpect(jsonPath("$.violations[0].field").value("dateTo"));
    }

    private static CounterpartyCandidate candidate(Counterparty entry) {
        return new CounterpartyCandidate(entry.name(), entry.unp(), entry.counterpartyId(), null,
                List.of(new CounterpartyAccount(
                        entry.account(), entry.counterpartyId(), entry.bankName(), entry.bankBic())),
                0.9, List.of(MatchMethod.TRIGRAM));
    }
}
