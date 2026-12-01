package by.bankagent.forecast.cashflow.api;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import by.bankagent.contracts.common.HeaderNames;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest(properties = "platform.audit.enabled=false")
@AutoConfigureMockMvc
class ForecastApiTest {

    private static final long CLIENT_ID = 2000000022L;
    private static final String ACCOUNT = "BY66BPSB30121962750139330012";
    private static final String FORECASTS = "/internal/v1/clients/" + CLIENT_ID + "/forecasts";
    private static final String BALANCES = "/internal/v1/clients/" + CLIENT_ID + "/balances";
    private static final String PAYMENTS = "/internal/v1/clients/" + CLIENT_ID + "/payments";
    private static final String PROBLEM_JSON = "application/problem+json";

    private static final String BALANCES_JSON = """
            {
              "clientId": 2000000022,
              "balances": [{"account": "%s", "currency": "BYN", "balance": "18.00"}],
              "unavailable": [],
              "totals": [{"currency": "BYN", "amount": "18.00"}]
            }""".formatted(ACCOUNT);
    private static final String PAYMENTS_JSON = """
            {"items": [
              %s,
              %s,
              %s,
              {"documentId": 20095387, "status": "REJECTED", "statusDescription": "Недостаточно средств",
               "documentDate": "2026-11-29", "amount": "1780.00", "currency": "BYN", "payerAccount": "%s",
               "recipientName": "ООО Дзета", "recipientUnp": "200000106", "favorite": false,
               "createdByUserId": 30700047},
              {"documentId": 20095390, "status": "ACCEPTED", "documentDate": "2026-12-01", "amount": "920.40",
               "currency": "BYN", "purpose": "Оплата по счёту 118", "payerAccount": "%s",
               "recipientName": "ООО Дзета", "recipientUnp": "200000106", "receivedAt": "2026-12-01T06:15:00Z",
               "favorite": false, "createdByUserId": 30700047}
            ]}""".formatted(
                    rent(20095290, "2026-09-02"), rent(20095326, "2026-10-02"), rent(20095358, "2026-11-02"),
                    ACCOUNT, ACCOUNT);

    @RegisterExtension
    static final WireMockExtension BANK_ADAPTER = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    @Autowired
    private MockMvc mockMvc;

    @DynamicPropertySource
    static void bankAdapter(DynamicPropertyRegistry registry) {
        registry.add("platform.http.clients.bank-adapter.base-url", BANK_ADAPTER::baseUrl);
    }

    @Test
    void forecastsShortfallFromBalanceRegularPaymentAndAcceptedDocument() throws Exception {
        BANK_ADAPTER.stubFor(get(urlPathEqualTo(BALANCES)).willReturn(okJson(BALANCES_JSON)));
        BANK_ADAPTER.stubFor(get(urlPathEqualTo(PAYMENTS)).willReturn(okJson(PAYMENTS_JSON)));

        ResultActions response = forecast("{}");

        response.andExpect(status().isOk())
                .andExpect(jsonPath("$.calculatedAt").value("2026-12-01T09:00:00Z"))
                .andExpect(jsonPath("$.horizonFrom").value("2026-12-01"))
                .andExpect(jsonPath("$.horizonTo").value("2026-12-31"))
                .andExpect(jsonPath("$.currency").value("BYN"))
                .andExpect(jsonPath("$.balances[0].account").value(ACCOUNT))
                .andExpect(jsonPath("$.balances[0].balance").value("18.00"))
                .andExpect(jsonPath("$.unavailableAccounts").isEmpty())
                .andExpect(jsonPath("$.currentBalance").value("18.00"))
                .andExpect(jsonPath("$.expectedDebits", hasSize(2)))
                .andExpect(jsonPath("$.expectedDebits[0].date").value("2026-12-01"))
                .andExpect(jsonPath("$.expectedDebits[0].amount").value("920.40"))
                .andExpect(jsonPath("$.expectedDebits[0].basis").value("ACCEPTED_DOCUMENT"))
                .andExpect(jsonPath("$.expectedDebits[0].confidence").value("HIGH"))
                .andExpect(jsonPath("$.expectedDebits[0].recipientName").value("ООО Дзета"))
                .andExpect(jsonPath("$.expectedDebits[0].sourceDocumentIds", contains(20095390)))
                .andExpect(jsonPath("$.expectedDebits[1].date").value("2026-12-02"))
                .andExpect(jsonPath("$.expectedDebits[1].amount").value("950.00"))
                .andExpect(jsonPath("$.expectedDebits[1].account").value(ACCOUNT))
                .andExpect(jsonPath("$.expectedDebits[1].recipientUnp").value("200000117"))
                .andExpect(jsonPath("$.expectedDebits[1].basis").value("REGULAR_PAYMENT"))
                .andExpect(jsonPath("$.expectedDebits[1].sourceDocumentIds", contains(20095290, 20095326, 20095358)))
                .andExpect(jsonPath("$.totalExpectedDebits").value("1870.40"))
                .andExpect(jsonPath("$.projectedBalance").value("-1852.40"))
                .andExpect(jsonPath("$.enough").value(false))
                .andExpect(jsonPath("$.shortfall").value("1852.40"))
                .andExpect(jsonPath("$.granularity").value("DAY"))
                .andExpect(jsonPath("$.balanceLine", hasSize(31)))
                .andExpect(jsonPath("$.balanceLine[0].balance").value("-902.40"))
                .andExpect(jsonPath("$.balanceLine[30].date").value("2026-12-31"))
                .andExpect(jsonPath("$.balanceLine[30].balance").value("-1852.40"))
                .andExpect(jsonPath("$.facts[0].text").value("Остаток на счёте " + ACCOUNT + ": 18.00 BYN."))
                .andExpect(jsonPath("$.facts[0].sources[0].type").value("ACCOUNT_BALANCE"))
                .andExpect(jsonPath("$.facts[0].sources[0].api").value("GET /api/v1/accounts/{accountNumber}/balance"))
                .andExpect(jsonPath("$.facts[0].sources[0].entityId").value(ACCOUNT))
                .andExpect(jsonPath("$.assumptions[0].text", containsString("повторится 02.12.2026")))
                .andExpect(jsonPath("$.gaps[0].text").value("Банк не отдаёт поступления на счета."));
        BANK_ADAPTER.verify(getRequestedFor(urlPathEqualTo(PAYMENTS)).withQueryParam("dateFrom", equalTo("2026-06-01")));
    }

    @Test
    void countsPlannedPaymentFromRequest() throws Exception {
        BANK_ADAPTER.stubFor(get(urlPathEqualTo(BALANCES)).willReturn(okJson(BALANCES_JSON)));
        BANK_ADAPTER.stubFor(get(urlPathEqualTo(PAYMENTS)).willReturn(okJson("{\"items\": []}")));

        ResultActions response = forecast("""
                {"horizonDays": 7, "account": "%s",
                 "plannedPayments": [{"amount": "18", "date": "2026-12-05", "description": "поставщику"}]}"""
                .formatted(ACCOUNT));

        response.andExpect(status().isOk())
                .andExpect(jsonPath("$.horizonTo").value("2026-12-08"))
                .andExpect(jsonPath("$.expectedDebits", hasSize(1)))
                .andExpect(jsonPath("$.expectedDebits[0].basis").value("PLANNED_BY_USER"))
                .andExpect(jsonPath("$.expectedDebits[0].amount").value("18.00"))
                .andExpect(jsonPath("$.expectedDebits[0].account").value(ACCOUNT))
                .andExpect(jsonPath("$.expectedDebits[0].description").value("поставщику"))
                .andExpect(jsonPath("$.projectedBalance").value("0.00"))
                .andExpect(jsonPath("$.enough").value(true))
                .andExpect(jsonPath("$.shortfall").value("0.00"));
    }

    @Test
    void passesBankErrorOnWithItsCodeInsteadOfForecast() throws Exception {
        BANK_ADAPTER.stubFor(get(urlPathEqualTo(BALANCES)).willReturn(okJson(BALANCES_JSON)));
        BANK_ADAPTER.stubFor(get(urlPathEqualTo(PAYMENTS)).willReturn(aResponse()
                .withStatus(502)
                .withHeader("Content-Type", PROBLEM_JSON)
                .withBody("""
                        {"status": 502, "code": "BANK_UNAVAILABLE", "retryable": true,
                         "detail": "Банк временно недоступен. Попробуйте повторить запрос через минуту."}""")));

        ResultActions response = forecast("{}");

        response.andExpect(status().isBadGateway())
                .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("BANK_UNAVAILABLE"))
                .andExpect(jsonPath("$.retryable").value(true))
                .andExpect(jsonPath("$.detail")
                        .value("Банк временно недоступен. Попробуйте повторить запрос через минуту."))
                .andExpect(jsonPath("$.projectedBalance").doesNotExist());
    }

    @Test
    void answersWithReasonCodeWhenNoBalanceIsAvailable() throws Exception {
        BANK_ADAPTER.stubFor(get(urlPathEqualTo(BALANCES)).willReturn(okJson("""
                {"clientId": 2000000022, "balances": [], "totals": [],
                 "unavailable": [{"account": "%s", "reason": "BANK_TIMEOUT", "message": "Банк не ответил вовремя."}]}"""
                .formatted(ACCOUNT))));

        ResultActions response = forecast("{}");

        response.andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.code").value("BANK_TIMEOUT"))
                .andExpect(jsonPath("$.retryable").value(true));
    }

    @Test
    void rejectsBothHorizonsWithExplanation() throws Exception {
        ResultActions response = forecast("""
                {"horizonDays": 7, "horizonDate": "2026-12-08"}""");

        response.andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("FORECAST_HORIZON_INVALID"))
                .andExpect(jsonPath("$.detail", containsString("не дальше 366 дней")));
    }

    @Test
    void rejectsPlannedPaymentOutsideHorizonInRequestedLanguage() throws Exception {
        ResultActions response = mockMvc.perform(post(FORECASTS)
                .contentType(MediaType.APPLICATION_JSON)
                .header(HeaderNames.ACCEPT_LANGUAGE, "en")
                .content("""
                        {"horizonDays": 7, "plannedPayments": [{"amount": "100.00", "date": "2026-12-09"}]}"""));

        response.andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("PLANNED_PAYMENT_INVALID"))
                .andExpect(jsonPath("$.detail", containsString("from 01.12.2026 to 08.12.2026")));
    }

    @Test
    void rejectsNonPositiveHorizonDaysAsValidationError() throws Exception {
        ResultActions response = forecast("""
                {"horizonDays": 0}""");

        response.andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.violations[0].field").value("horizonDays"));
    }

    private ResultActions forecast(String body) throws Exception {
        return mockMvc.perform(post(FORECASTS).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static String rent(long documentId, String date) {
        return """
                {"documentId": %d, "status": "EXECUTED", "documentDate": "%s", "documentNumber": "2026001",
                 "amount": "950.00", "currency": "BYN", "purpose": "Арендная плата по договору № 23",
                 "payerAccount": "%s", "payerUnp": "915081561",
                 "recipientName": "ООО Складской комплекс Орбита", "recipientUnp": "200000117",
                 "recipientAccount": "BY90BPSB30121962750139510000", "recipientBankBic": "BPSBBY2X",
                 "reference": "IFT00000%d", "receivedAt": "%sT09:07:00Z", "executedAt": "%sT09:10:23Z",
                 "favorite": false, "createdByUserId": 30700047}""".formatted(documentId, date, ACCOUNT, documentId, date, date);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FixedClock {

        @Bean
        Clock clock() {
            return Clock.fixed(Instant.parse("2026-12-01T09:00:00Z"), ZoneOffset.UTC);
        }
    }
}
