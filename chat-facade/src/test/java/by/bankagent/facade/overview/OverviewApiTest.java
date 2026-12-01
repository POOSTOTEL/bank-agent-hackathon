package by.bankagent.facade.overview;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import by.bankagent.contracts.bankadapter.AccountBalance;
import by.bankagent.contracts.bankadapter.BalancesResponse;
import by.bankagent.contracts.bankadapter.CurrencyTotal;
import by.bankagent.contracts.bankadapter.Payment;
import by.bankagent.contracts.bankadapter.PaymentList;
import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.bankadapter.UnavailableAccount;
import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.contracts.common.Money;
import by.bankagent.facade.support.FacadeIntegrationTest;
import by.bankagent.facade.support.Fixtures;
import com.github.tomakehurst.wiremock.client.WireMock;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import tools.jackson.databind.JsonNode;

class OverviewApiTest extends FacadeIntegrationTest {

    private static final String BALANCES = "/internal/v1/clients/" + Fixtures.CLIENT_ID + "/balances";
    private static final String PAYMENTS_PATH = "/internal/v1/clients/" + Fixtures.CLIENT_ID + "/payments";

    @Test
    void showsBalancesAndTheLatestPaymentsSentToTheBank() throws Exception {
        clock.setTo(Instant.parse("2026-11-30T22:30:00Z"));
        String authorization = signIn(Fixtures.CLIENT_ID);
        bankHasBalances();
        List<Payment> payments = new ArrayList<>();
        payments.add(Fixtures.payment(1, PaymentStatus.DRAFT, null));
        payments.add(Fixtures.payment(2, PaymentStatus.READY_TO_SIGN, "2026-11-29"));
        for (int day = 1; day <= 12; day++) {
            payments.add(Fixtures.payment(100 + day, PaymentStatus.EXECUTED, "2026-11-%02d".formatted(day)));
        }
        payments.add(Fixtures.payment(200, PaymentStatus.REJECTED, "2026-11-20"));
        payments.add(Fixtures.payment(201, PaymentStatus.ACCEPTED, "2026-11-20"));
        BANK_ADAPTER.stubFor(WireMock.get(urlPathEqualTo(PAYMENTS_PATH))
                .willReturn(okJson(json.writeValueAsString(new PaymentList(payments)))));

        JsonNode overview = body(mvc.perform(get("/api/v1/overview").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk()).andReturn());

        assertConformsTo("Overview", overview);
        assertThat(overview.get("balances").get(0).get("balance").asString()).isEqualTo("18.00");
        assertThat(overview.get("totals").get(0).get("amount").asString()).isEqualTo("18.00");
        assertThat(overview.get("unavailableAccounts").get(0).get("reason").asString()).isEqualTo("BANK_UNAVAILABLE");
        assertThat(overview.get("unavailableSections")).isEmpty();
        assertThat(overview.get("recentPayments")).hasSize(10);
        assertThat(documentIds(overview)).containsExactly(201L, 200L, 112L, 111L, 110L, 109L, 108L, 107L, 106L, 105L);
        // The bank day of 2026-11-30T22:30Z is already December 1 in Minsk.
        BANK_ADAPTER.verify(getRequestedFor(urlPathEqualTo(PAYMENTS_PATH))
                .withQueryParam("dateFrom", equalTo("2026-09-02")));
    }

    @Test
    void reportsTheSectionTheBankDidNotGiveAndKeepsTheOther() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        bankHasBalances();
        BANK_ADAPTER.stubFor(WireMock.get(urlPathEqualTo(PAYMENTS_PATH))
                .willReturn(problem(504, "BANK_TIMEOUT", "Банк не ответил вовремя.", true)));

        JsonNode overview = body(mvc.perform(get("/api/v1/overview").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk()).andReturn());

        assertConformsTo("Overview", overview);
        assertThat(overview.get("balances")).hasSize(1);
        assertThat(overview.get("recentPayments")).isEmpty();
        JsonNode unavailable = overview.get("unavailableSections").get(0);
        assertThat(overview.get("unavailableSections")).hasSize(1);
        assertThat(unavailable.get("section").asString()).isEqualTo("RECENT_PAYMENTS");
        assertThat(unavailable.get("code").asString()).isEqualTo("BANK_TIMEOUT");
        assertThat(unavailable.get("message").asString()).isEqualTo("Банк не ответил вовремя.");
    }

    @Test
    void reportsBothSectionsWhenTheBankIsDown() throws Exception {
        String authorization = signIn(Fixtures.CLIENT_ID);
        BANK_ADAPTER.stubFor(WireMock.get(urlEqualTo(BALANCES))
                .willReturn(problem(502, "BANK_UNAVAILABLE", "Банк временно недоступен.", true)));
        BANK_ADAPTER.stubFor(WireMock.get(urlPathEqualTo(PAYMENTS_PATH))
                .willReturn(problem(502, "BANK_UNAVAILABLE", "Банк временно недоступен.", true)));

        JsonNode overview = body(mvc.perform(get("/api/v1/overview").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk()).andReturn());

        assertConformsTo("Overview", overview);
        assertThat(overview.get("balances")).isEmpty();
        assertThat(overview.get("totals")).isEmpty();
        assertThat(overview.get("unavailableSections")).hasSize(2);
        assertThat(overview.get("unavailableSections").get(0).get("section").asString()).isEqualTo("BALANCES");
        assertThat(overview.get("unavailableSections").get(1).get("section").asString()).isEqualTo("RECENT_PAYMENTS");
    }

    private void bankHasBalances() {
        Money balance = new Money(new BigDecimal("18.00"));
        BalancesResponse balances = new BalancesResponse(Fixtures.CLIENT_ID,
                List.of(new AccountBalance(Fixtures.PAYER_ACCOUNT, "BYN", balance)),
                List.of(new UnavailableAccount("BY13AKBB30120000000050000000", CommonErrorCode.BANK_UNAVAILABLE,
                        "Остаток по счёту временно недоступен.")),
                List.of(new CurrencyTotal("BYN", balance)));
        BANK_ADAPTER.stubFor(WireMock.get(urlEqualTo(BALANCES)).willReturn(okJson(json.writeValueAsString(balances))));
    }

    private static List<Long> documentIds(JsonNode overview) {
        List<Long> ids = new ArrayList<>();
        overview.get("recentPayments").forEach(payment -> ids.add(payment.get("documentId").asLong()));
        return ids;
    }
}
