package by.bankagent.payment.search;

import static by.bankagent.payment.support.Bank.ALFA;
import static by.bankagent.payment.support.Bank.ASTRA_FIRST;
import static by.bankagent.payment.support.Bank.BETA;
import static by.bankagent.payment.support.Bank.CLIENT;
import static by.bankagent.payment.support.PaymentFixture.emptyDraft;
import static by.bankagent.payment.support.PaymentFixture.payment;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;

import by.bankagent.contracts.bankadapter.Counterparty;
import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.payment.PaymentSearchRequest;
import by.bankagent.contracts.payment.PaymentSort;
import by.bankagent.contracts.retrieval.CounterpartyAccount;
import by.bankagent.contracts.retrieval.CounterpartyCandidate;
import by.bankagent.contracts.retrieval.MatchMethod;
import by.bankagent.contracts.retrieval.ResolveCounterpartyResponse;
import by.bankagent.payment.support.BankAdapterFake;
import by.bankagent.payment.support.ServiceTest;
import org.junit.jupiter.api.Test;

class PaymentSearchApiTest extends ServiceTest {

    private static final PaymentSearchRequest EVERYTHING_BY_DEFAULT =
            new PaymentSearchRequest(null, null, null, null, null, null, null, null, null);

    @Test
    void findsExecutedAndAcceptedNewestFirstWithTheirSources() throws Exception {
        bank.hasPayments(CLIENT,
                payment(1).on(LocalDate.of(2026, 11, 10)).build(),
                payment(2).status(PaymentStatus.ACCEPTED).on(LocalDate.of(2026, 11, 12)).reference(null).build(),
                emptyDraft(3).build(),
                payment(4).status(PaymentStatus.REJECTED).on(LocalDate.of(2026, 11, 20)).build());

        api.search(CLIENT, EVERYTHING_BY_DEFAULT)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payments[*].documentId").value(contains(2, 1)))
                .andExpect(jsonPath("$.totalMatched").value(2))
                .andExpect(jsonPath("$.filters.statuses").value(contains("EXECUTED", "ACCEPTED")))
                .andExpect(jsonPath("$.filters.sort").value("DATE_DESC"))
                .andExpect(jsonPath("$.filters.limit").value(20))
                .andExpect(jsonPath("$.filters.counterpartyUnp").doesNotExist())
                .andExpect(jsonPath("$.sources[*].type").value(contains("PAYMENT_DOCUMENT", "PAYMENT_DOCUMENT")))
                .andExpect(jsonPath("$.sources[*].entityId").value(contains("2", "1")))
                .andExpect(jsonPath("$.sources[1].reference").value("IFT000001"))
                .andExpect(jsonPath("$.sources[0].api").isNotEmpty())
                .andExpect(jsonPath("$.suggestions").value(empty()));
    }

    @Test
    void returnsDraftsAndRejectedOnlyWhenAsked() throws Exception {
        bank.hasPayments(CLIENT, payment(1).build(), emptyDraft(3).build(),
                payment(4).status(PaymentStatus.REJECTED).build());

        api.search(CLIENT, withStatuses(List.of(PaymentStatus.DRAFT, PaymentStatus.REJECTED)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payments[*].documentId").value(contains(4, 3)))
                .andExpect(jsonPath("$.filters.statuses").value(contains("DRAFT", "REJECTED")));
    }

    @Test
    void limitCutsTheListButNotTheMatchCount() throws Exception {
        bank.hasPayments(CLIENT,
                payment(1).amount("10.00").build(),
                payment(2).amount("30.00").build(),
                payment(3).amount("20.00").build());

        api.search(CLIENT, new PaymentSearchRequest(null, null, null, null, null, null, null, PaymentSort.AMOUNT_DESC, 2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payments[*].documentId").value(contains(2, 3)))
                .andExpect(jsonPath("$.payments[0].amount").value("30.00"))
                .andExpect(jsonPath("$.totalMatched").value(3))
                .andExpect(jsonPath("$.filters.limit").value(2));
    }

    @Test
    void appliesPeriodAmountAndPurposeTogether() throws Exception {
        bank.hasPayments(CLIENT,
                payment(1).on(LocalDate.of(2026, 11, 1)).amount("100.00").purpose("Аренда офиса").build(),
                payment(2).on(LocalDate.of(2026, 10, 31)).amount("100.00").purpose("Аренда офиса").build(),
                payment(3).on(LocalDate.of(2026, 11, 30)).amount("100.01").purpose("Аренда офиса").build(),
                payment(4).on(LocalDate.of(2026, 11, 15)).amount("50.00").purpose("Связь").build());

        api.search(CLIENT, new PaymentSearchRequest(null, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30),
                        Money.parse("50.00"), Money.parse("100.00"), "АРЕНДА", null, null, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payments[*].documentId").value(contains(1)))
                .andExpect(jsonPath("$.filters.dateFrom").value("2026-11-01"))
                .andExpect(jsonPath("$.filters.amountTo").value("100.00"))
                .andExpect(jsonPath("$.filters.purposeContains").value("АРЕНДА"));
    }

    @Test
    void filtersByTheCounterpartyTheResolverFound() throws Exception {
        bank.hasPayments(CLIENT, payment(1).to(ALFA).build(), payment(2).to(BETA).build());
        bank.resolves(CLIENT, resolution("альфа", List.of(candidate(ALFA)), List.of(), false));

        api.search(CLIENT, byCounterparty(" альфа "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payments[*].documentId").value(contains(1)))
                .andExpect(jsonPath("$.filters.counterpartyUnp").value(ALFA.unp()))
                .andExpect(jsonPath("$.filters.counterpartyName").value(ALFA.name()));

        assertThat(bank.requests(postRequestedFor(urlPathEqualTo(
                        "/internal/v1/clients/" + CLIENT + "/counterparties/resolve"))
                .withRequestBody(equalToJson("{\"query\":\"альфа\"}", true, true)))).hasSize(1);
    }

    @Test
    void emptyResultOffersTheWiderPeriodWithItsDates() throws Exception {
        bank.hasPayments(CLIENT,
                payment(1).on(LocalDate.of(2026, 9, 5)).build(),
                payment(2).on(LocalDate.of(2026, 10, 20)).build());

        api.search(CLIENT, new PaymentSearchRequest(null, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30),
                        null, null, null, null, null, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payments").value(empty()))
                .andExpect(jsonPath("$.totalMatched").value(0))
                .andExpect(jsonPath("$.suggestions", hasSize(1)))
                .andExpect(jsonPath("$.suggestions[0].type").value("WIDEN_PERIOD"))
                .andExpect(jsonPath("$.suggestions[0].dateFrom").value("2026-09-05"))
                .andExpect(jsonPath("$.suggestions[0].dateTo").value("2026-11-30"))
                .andExpect(jsonPath("$.suggestions[0].text").value(
                        "За указанный период платежей нет. Подходящие платежи есть с 05.09.2026 по 30.11.2026: "
                                + "повторите поиск за этот период."));
    }

    @Test
    void emptyResultForAnUnknownCounterpartyOffersLookAlikes() throws Exception {
        bank.hasPayments(CLIENT, payment(1).build());
        bank.resolves(CLIENT, resolution("Астро", List.of(), List.of(candidate(ASTRA_FIRST)), false));

        api.search(CLIENT, byCounterparty("Астро"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payments").value(empty()))
                .andExpect(jsonPath("$.suggestions", hasSize(1)))
                .andExpect(jsonPath("$.suggestions[0].type").value("SIMILAR_COUNTERPARTY"))
                .andExpect(jsonPath("$.suggestions[0].counterparty").value(ASTRA_FIRST.name()));
    }

    @Test
    void counterpartyUnknownToEveryoneIsSaidSo() throws Exception {
        bank.hasPayments(CLIENT, payment(1).build());
        bank.resolves(CLIENT, resolution("Зета", List.of(), List.of(), false));

        api.search(CLIENT, byCounterparty("Зета"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.suggestions[0].type").value("RELAX_FILTERS"))
                .andExpect(jsonPath("$.suggestions[0].text").value(
                        "Контрагент «Зета» не найден ни в справочнике, ни в истории платежей. "
                                + "Уточните название или укажите УНП."));
    }

    @Test
    void twoEquallyGoodCounterpartiesNeedAChoice() throws Exception {
        bank.hasPayments(CLIENT, payment(1).build());
        bank.resolves(CLIENT, resolution("бета", List.of(candidate(BETA), candidate(ALFA)), List.of(), true));

        api.search(CLIENT, byCounterparty("бета"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("COUNTERPARTY_AMBIGUOUS"))
                .andExpect(jsonPath("$.candidates[*].unp").value(contains(BETA.unp(), ALFA.unp())));
    }

    @Test
    void passesOnTheBankErrorWithItsCode() throws Exception {
        bank.failsOn(BankAdapterFake.paymentsOf(CLIENT), CommonErrorCode.BANK_UNAVAILABLE);

        api.search(CLIENT, EVERYTHING_BY_DEFAULT)
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("BANK_UNAVAILABLE"))
                .andExpect(jsonPath("$.retryable").value(true));
    }

    @Test
    void refusesReversedPeriodAndAmountRange() throws Exception {
        api.search(CLIENT, new PaymentSearchRequest(null, LocalDate.of(2026, 11, 2), LocalDate.of(2026, 11, 1),
                        null, null, null, null, null, null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        api.search(CLIENT, new PaymentSearchRequest(null, null, null,
                        Money.parse("100.01"), Money.parse("100.00"), null, null, null, null))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void refusesLimitAboveTheMaximum() throws Exception {
        api.search(CLIENT, new PaymentSearchRequest(null, null, null, null, null, null, null, null,
                        PaymentSearchRequest.MAX_LIMIT + 1))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    private static PaymentSearchRequest byCounterparty(String counterparty) {
        return new PaymentSearchRequest(counterparty, null, null, null, null, null, null, null, null);
    }

    private static PaymentSearchRequest withStatuses(List<PaymentStatus> statuses) {
        return new PaymentSearchRequest(null, null, null, null, null, null, statuses, null, null);
    }

    private static ResolveCounterpartyResponse resolution(
            String query, List<CounterpartyCandidate> candidates, List<CounterpartyCandidate> similar,
            boolean ambiguous) {
        return new ResolveCounterpartyResponse(query, candidates, similar, ambiguous, false);
    }

    private static CounterpartyCandidate candidate(Counterparty entry) {
        return new CounterpartyCandidate(entry.name(), entry.unp(), entry.counterpartyId(), null,
                List.of(new CounterpartyAccount(
                        entry.account(), entry.counterpartyId(), entry.bankName(), entry.bankBic())),
                0.9, List.of(MatchMethod.TRIGRAM));
    }
}
