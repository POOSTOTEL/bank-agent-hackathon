package by.bankagent.bankadapter.balance;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import by.bankagent.bankadapter.support.BankAdapterApiTest;
import by.bankagent.bankadapter.support.BankJson;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpHeaders;

class BalancesApiTest extends BankAdapterApiTest {

    private static final String BALANCES_URL = "/internal/v1/clients/" + CLIENT_ID + "/balances";
    private static final String BANK_PROFILE_URL = "/api/v1/clients/" + CLIENT_ID;
    private static final String USD_ACCOUNT = "BY12BPSB30121962750138400030";

    @Test
    void returnsTheBalanceOfEveryAccountAndTheTotalPerCurrency() throws Exception {
        BANK.stubFor(WireMock.get(BANK_PROFILE_URL)
                .willReturn(okJson(BankJson.profile(CLIENT_ID, ACCOUNT, USD_ACCOUNT, SECOND_ACCOUNT))));
        BANK.stubFor(WireMock.get(balanceUrl(ACCOUNT)).willReturn(okJson(BankJson.balance(ACCOUNT, "24950.10"))));
        BANK.stubFor(WireMock.get(balanceUrl(USD_ACCOUNT)).willReturn(okJson("""
                {"accountNumber": "BY12BPSB30121962750138400030", "clientId": 2000000020,
                 "currency": {"code": "840", "alphaCode": "USD"}, "balance": "100.00"}""")));
        BANK.stubFor(WireMock.get(balanceUrl(SECOND_ACCOUNT)).willReturn(okJson(BankJson.balance(SECOND_ACCOUNT, "19830.20"))));

        mockMvc.perform(get(BALANCES_URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clientId").value(CLIENT_ID))
                .andExpect(jsonPath("$.balances", hasSize(3)))
                .andExpect(jsonPath("$.balances[0].account").value(ACCOUNT))
                .andExpect(jsonPath("$.balances[0].currency").value("BYN"))
                .andExpect(jsonPath("$.balances[0].balance").value("24950.10"))
                .andExpect(jsonPath("$.balances[1].account").value(USD_ACCOUNT))
                .andExpect(jsonPath("$.balances[1].currency").value("USD"))
                .andExpect(jsonPath("$.balances[1].balance").value("100.00"))
                .andExpect(jsonPath("$.balances[2].balance").value("19830.20"))
                .andExpect(jsonPath("$.unavailable", empty()))
                .andExpect(jsonPath("$.totals", hasSize(2)))
                .andExpect(jsonPath("$.totals[0].currency").value("BYN"))
                .andExpect(jsonPath("$.totals[0].amount").value("44780.30"))
                .andExpect(jsonPath("$.totals[1].currency").value("USD"))
                .andExpect(jsonPath("$.totals[1].amount").value("100.00"));
    }

    @Test
    void asksEveryBalanceWithTheTokenOfTheClient() throws Exception {
        BANK.stubFor(WireMock.get(BANK_PROFILE_URL).willReturn(okJson(BankJson.profile(CLIENT_ID, ACCOUNT))));
        BANK.stubFor(WireMock.get(balanceUrl(ACCOUNT)).willReturn(okJson(BankJson.balance(ACCOUNT, "24950.00"))));

        mockMvc.perform(get(BALANCES_URL)).andExpect(status().isOk());

        LoggedRequest request = BANK.findAll(getRequestedFor(urlEqualTo(balanceUrl(ACCOUNT)))).getFirst();
        String token = request.getHeader(HttpHeaders.AUTHORIZATION).substring("Bearer ".length());
        String claims = new String(Base64.getUrlDecoder().decode(token.split("\\.")[1]), StandardCharsets.UTF_8);
        assertThat(claims).contains("\"clientId\":" + CLIENT_ID);
    }

    @ParameterizedTest
    @CsvSource({
            "502, ABS_UNAVAILABLE,   BANK_UNAVAILABLE,  3, Банк временно недоступен. Попробуйте повторить запрос через минуту.",
            "504, ABS_TIMEOUT,       BANK_TIMEOUT,      3, Банк не ответил вовремя. Попробуйте повторить запрос через минуту.",
            "404, ACCOUNT_NOT_FOUND, ACCOUNT_NOT_FOUND, 1, Счёт не найден в банке. Проверьте номер счёта.",
            "403, ACCESS_DENIED,     ACCESS_DENIED,     1, Нет доступа к этим данным.",
            "400, INVALID_ACCOUNT_NUMBER, BANK_REJECTED_REQUEST, 1, Банк не принял запрос. Повтор не поможет: обратитесь в поддержку.",
    })
    void listsAnAccountTheBankFailedForAsUnavailableAndKeepsTheRest(
            int bankStatus, String bankCode, String reason, int attempts, String message) throws Exception {
        BANK.stubFor(WireMock.get(BANK_PROFILE_URL).willReturn(okJson(BankJson.profile(CLIENT_ID, ACCOUNT, SECOND_ACCOUNT))));
        BANK.stubFor(WireMock.get(balanceUrl(ACCOUNT)).willReturn(aResponse().withStatus(bankStatus)
                .withBody(BankJson.codedError(bankCode, "Сбой при получении остатка"))));
        BANK.stubFor(WireMock.get(balanceUrl(SECOND_ACCOUNT)).willReturn(okJson(BankJson.balance(SECOND_ACCOUNT, "19830.00"))));

        mockMvc.perform(get(BALANCES_URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balances", hasSize(1)))
                .andExpect(jsonPath("$.balances[0].account").value(SECOND_ACCOUNT))
                .andExpect(jsonPath("$.unavailable", hasSize(1)))
                .andExpect(jsonPath("$.unavailable[0].account").value(ACCOUNT))
                .andExpect(jsonPath("$.unavailable[0].reason").value(reason))
                .andExpect(jsonPath("$.unavailable[0].message").value(message))
                .andExpect(jsonPath("$.totals", hasSize(1)))
                .andExpect(jsonPath("$.totals[0].amount").value("19830.00"));

        BANK.verify(attempts, getRequestedFor(urlEqualTo(balanceUrl(ACCOUNT))));
        BANK.verify(1, getRequestedFor(urlEqualTo(balanceUrl(SECOND_ACCOUNT))));
    }

    @Test
    void explainsAnUnavailableAccountInEnglishOnRequest() throws Exception {
        BANK.stubFor(WireMock.get(BANK_PROFILE_URL).willReturn(okJson(BankJson.profile(CLIENT_ID, ACCOUNT))));
        BANK.stubFor(WireMock.get(balanceUrl(ACCOUNT)).willReturn(aResponse().withStatus(404)
                .withBody(BankJson.codedError("ACCOUNT_NOT_FOUND", "Счет не найден"))));

        mockMvc.perform(get(BALANCES_URL).header(HttpHeaders.ACCEPT_LANGUAGE, "en"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balances", empty()))
                .andExpect(jsonPath("$.totals", empty()))
                .andExpect(jsonPath("$.unavailable[0].reason").value("ACCOUNT_NOT_FOUND"))
                .andExpect(jsonPath("$.unavailable[0].message")
                        .value("The account was not found in the bank. Check the account number."));
    }

    @Test
    void returnsEmptyListsForAClientWithoutAccounts() throws Exception {
        BANK.stubFor(WireMock.get(BANK_PROFILE_URL).willReturn(okJson(BankJson.profile(CLIENT_ID))));

        mockMvc.perform(get(BALANCES_URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clientId").value(CLIENT_ID))
                .andExpect(jsonPath("$.balances", empty()))
                .andExpect(jsonPath("$.unavailable", empty()))
                .andExpect(jsonPath("$.totals", empty()));
    }

    @Test
    void failsAsAWholeWhenTheBankDoesNotKnowTheClient() throws Exception {
        BANK.stubFor(WireMock.get(BANK_PROFILE_URL).willReturn(aResponse().withStatus(404)
                .withBody(BankJson.error(404, "Клиент с id=2000000020 не найден"))));

        mockMvc.perform(get(BALANCES_URL))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CLIENT_NOT_FOUND"));
    }

    private static String balanceUrl(String account) {
        return "/api/v1/accounts/" + account + "/balance";
    }
}
