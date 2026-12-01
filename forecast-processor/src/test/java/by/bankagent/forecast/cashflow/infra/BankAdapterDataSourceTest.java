package by.bankagent.forecast.cashflow.infra;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.forecast.cashflow.AccountFunds;
import by.bankagent.forecast.cashflow.BankDocument;
import by.bankagent.forecast.cashflow.BankDocument.State;
import by.bankagent.forecast.cashflow.ClientFunds;
import by.bankagent.forecast.cashflow.ForecastProperties;
import by.bankagent.forecast.cashflow.Recipient;
import by.bankagent.forecast.cashflow.TestData;
import by.bankagent.forecast.cashflow.UnavailableFunds;
import by.bankagent.platform.http.RestClientFactory;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.web.client.RestClient;

class BankAdapterDataSourceTest {

    private static final long CLIENT_ID = 2000000032L;
    private static final String BALANCES = "/internal/v1/clients/" + CLIENT_ID + "/balances";
    private static final String PAYMENTS = "/internal/v1/clients/" + CLIENT_ID + "/payments";
    private static final ForecastProperties PROPERTIES =
            new ForecastProperties(ZoneId.of("Europe/Minsk"), TestData.CURRENCY, 6, 3, 366, 62, TestData.RULES);

    @RegisterExtension
    static final WireMockExtension BANK_ADAPTER = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    private BankAdapterDataSource dataSource;

    @BeforeEach
    void connect() {
        RestClient restClient = RestClient.builder().baseUrl(BANK_ADAPTER.baseUrl()).build();
        dataSource = new BankAdapterDataSource(RestClientFactory.proxy(restClient, BankAdapterClient.class), PROPERTIES);
    }

    @Test
    void readsAvailableAndUnavailableBalances() {
        BANK_ADAPTER.stubFor(get(urlPathEqualTo(BALANCES)).willReturn(okJson("""
                {"clientId": 2000000032,
                 "balances": [{"account": "BY18BPSB30121962223439330121", "currency": "BYN", "balance": "110.00"}],
                 "unavailable": [{"account": "BY55BPSB30121865434563352010", "reason": "BANK_TIMEOUT",
                                  "message": "Банк не ответил вовремя."}],
                 "totals": [{"currency": "BYN", "amount": "110.00"}]}""")));

        ClientFunds funds = dataSource.funds(CLIENT_ID);

        assertThat(funds.available()).containsExactly(
                new AccountFunds("BY18BPSB30121962223439330121", "BYN", new BigDecimal("110.00")));
        assertThat(funds.unavailable()).containsExactly(new UnavailableFunds(
                "BY55BPSB30121865434563352010", CommonErrorCode.BANK_TIMEOUT, "Банк не ответил вовремя."));
    }

    @Test
    void readsExecutedDocumentWithExecutionDayInBankTimeZone() {
        BANK_ADAPTER.stubFor(get(urlPathEqualTo(PAYMENTS)).willReturn(okJson("""
                {"items": [{"documentId": 20095358, "status": "EXECUTED", "documentDate": "2026-11-02",
                            "amount": "6400.00", "currency": "BYN", "purpose": "Арендная плата",
                            "payerAccount": "BY18BPSB30121962223439330121",
                            "recipientName": "ООО Складской комплекс Орбита", "recipientUnp": "200000117",
                            "reference": "IFT0000020095358", "executedAt": "2026-11-02T21:30:00Z",
                            "favorite": false, "createdByUserId": 30700047}]}""")));

        List<BankDocument> documents = dataSource.documentsSince(CLIENT_ID, LocalDate.parse("2026-06-01"));

        assertThat(documents).containsExactly(new BankDocument(
                20095358,
                State.EXECUTED,
                "IFT0000020095358",
                LocalDate.parse("2026-11-02"),
                LocalDate.parse("2026-11-03"),
                new BigDecimal("6400.00"),
                "BYN",
                "BY18BPSB30121962223439330121",
                new Recipient("200000117", "ООО Складской комплекс Орбита"),
                "Арендная плата"));
        BANK_ADAPTER.verify(getRequestedFor(urlPathEqualTo(PAYMENTS)).withQueryParam("dateFrom", equalTo("2026-06-01")));
    }

    @Test
    void readsAcceptedDocumentWithoutOptionalRequisites() {
        BANK_ADAPTER.stubFor(get(urlPathEqualTo(PAYMENTS)).willReturn(okJson("""
                {"items": [{"documentId": 20095390, "status": "ACCEPTED", "favorite": false, "createdByUserId": 30700047}]}""")));

        List<BankDocument> documents = dataSource.documentsSince(CLIENT_ID, LocalDate.parse("2026-06-01"));

        assertThat(documents).containsExactly(new BankDocument(
                20095390, State.ACCEPTED, null, null, null, null, null, null, new Recipient(null, null), null));
    }

    @Test
    void leavesOutDocumentsThatMoveNoMoney() {
        BANK_ADAPTER.stubFor(get(urlPathEqualTo(PAYMENTS)).willReturn(okJson("""
                {"items": [
                  {"documentId": 1, "status": "DRAFT", "favorite": false, "createdByUserId": 30700047},
                  {"documentId": 2, "status": "READY_TO_SIGN", "favorite": false, "createdByUserId": 30700047},
                  {"documentId": 3, "status": "AWAITING_SECOND_SIGNATURE", "favorite": false, "createdByUserId": 30700047},
                  {"documentId": 4, "status": "REJECTED", "favorite": false, "createdByUserId": 30700047},
                  {"documentId": 5, "status": "UNKNOWN", "favorite": false, "createdByUserId": 30700047},
                  {"documentId": 6, "status": "ACCEPTED", "favorite": false, "createdByUserId": 30700047}
                ]}""")));

        List<BankDocument> documents = dataSource.documentsSince(CLIENT_ID, LocalDate.parse("2026-06-01"));

        assertThat(documents).extracting(BankDocument::documentId).containsExactly(6L);
    }
}
