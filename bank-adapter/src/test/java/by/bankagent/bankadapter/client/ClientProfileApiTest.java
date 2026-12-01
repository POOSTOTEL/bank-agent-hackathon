package by.bankagent.bankadapter.client;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.matching;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Base64;

import by.bankagent.bankadapter.support.BankAdapterApiTest;
import by.bankagent.bankadapter.support.BankJson;
import by.bankagent.contracts.common.HeaderNames;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class ClientProfileApiTest extends BankAdapterApiTest {

    private static final String PROFILE_URL = "/internal/v1/clients/" + CLIENT_ID;
    private static final String BANK_PROFILE_URL = "/api/v1/clients/" + CLIENT_ID;
    private static final String UUID_PATTERN = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    @Test
    void returnsNameUnpLegalFormAndAccountsOfTheClient() throws Exception {
        BANK.stubFor(WireMock.get(BANK_PROFILE_URL).willReturn(okJson(BankJson.profile(CLIENT_ID, ACCOUNT, SECOND_ACCOUNT))));

        mockMvc.perform(get(PROFILE_URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clientId").value(CLIENT_ID))
                .andExpect(jsonPath("$.name").value("Индивидуальный предприниматель Васин Александр Сергеевич"))
                .andExpect(jsonPath("$.unp").value("791006979"))
                .andExpect(jsonPath("$.type").value("SOLE_PROPRIETOR"))
                .andExpect(jsonPath("$.accounts", contains(ACCOUNT, SECOND_ACCOUNT)));
    }

    @Test
    void namesALegalEntityByItsLegalFormCode() throws Exception {
        BANK.stubFor(WireMock.get(BANK_PROFILE_URL).willReturn(okJson("""
                {"id": 2000000020, "name": "ОАО НЕФТЕХИМ", "unp": "100000030", "type": {"id": 1}, "accounts": []}""")));

        mockMvc.perform(get(PROFILE_URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("LEGAL_ENTITY"))
                .andExpect(jsonPath("$.accounts", empty()));
    }

    @Test
    void returnsNoLegalFormWhenTheBankGivesNoneOrAnUnknownOne() throws Exception {
        BANK.stubFor(WireMock.get(BANK_PROFILE_URL).willReturn(okJson("""
                {"id": 2000000020, "name": "ИП Краснов", "unp": "100000024", "type": {"id": null}}""")));

        mockMvc.perform(get(PROFILE_URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value(nullValue()))
                .andExpect(jsonPath("$.accounts", empty()));

        BANK.stubFor(WireMock.get(BANK_PROFILE_URL).willReturn(okJson("""
                {"id": 2000000020, "name": "ИП Краснов", "unp": "100000024", "type": {"id": 3}, "accounts": []}""")));

        mockMvc.perform(get(PROFILE_URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value(nullValue()));
    }

    @Test
    void answersClientNotFoundWithARussianTextByDefault() throws Exception {
        BANK.stubFor(WireMock.get(BANK_PROFILE_URL).willReturn(aResponse().withStatus(404)
                .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .withBody(BankJson.error(404, "Клиент с id=2000000020 не найден"))));

        mockMvc.perform(get(PROFILE_URL))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("CLIENT_NOT_FOUND"))
                .andExpect(jsonPath("$.retryable").value(false))
                .andExpect(jsonPath("$.detail").value("Клиент не найден в банке."));
    }

    @Test
    void answersInEnglishOnRequest() throws Exception {
        BANK.stubFor(WireMock.get(BANK_PROFILE_URL).willReturn(aResponse().withStatus(404)));

        mockMvc.perform(get(PROFILE_URL).header(HttpHeaders.ACCEPT_LANGUAGE, "en"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CLIENT_NOT_FOUND"))
                .andExpect(jsonPath("$.detail").value("The client was not found in the bank."));
    }

    @Test
    void authorizesInTheBankWithAJwtCarryingTheClientId() throws Exception {
        BANK.stubFor(WireMock.get(BANK_PROFILE_URL).willReturn(okJson(BankJson.profile(CLIENT_ID, ACCOUNT))));

        mockMvc.perform(get(PROFILE_URL)).andExpect(status().isOk());

        LoggedRequest request = BANK.findAll(getRequestedFor(urlEqualTo(BANK_PROFILE_URL))).getFirst();
        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        assertThat(authorization).startsWith("Bearer ");
        String[] tokenParts = authorization.substring("Bearer ".length()).split("\\.");
        assertThat(tokenParts).hasSize(3);
        JsonNode claims = JsonMapper.builder().build().readTree(Base64.getUrlDecoder().decode(tokenParts[1]));
        assertThat(claims.get("clientId").isIntegralNumber()).isTrue();
        assertThat(claims.get("clientId").asLong()).isEqualTo(CLIENT_ID);
        assertThat(claims.get("iat").asLong()).isEqualTo(NOW.getEpochSecond());
    }

    @Test
    void passesTheRequestIdOfTheCallerOnToTheBank() throws Exception {
        String requestId = "5f0c1d2e-8a4b-4c6d-9e7f-0a1b2c3d4e5f";
        BANK.stubFor(WireMock.get(BANK_PROFILE_URL).willReturn(okJson(BankJson.profile(CLIENT_ID, ACCOUNT))));

        mockMvc.perform(get(PROFILE_URL).header(HeaderNames.REQUEST_ID, requestId)).andExpect(status().isOk());

        BANK.verify(getRequestedFor(urlEqualTo(BANK_PROFILE_URL))
                .withHeader(HeaderNames.REQUEST_ID, equalTo(requestId)));
    }

    @Test
    void sendsANewUuidWhenTheRequestIdOfTheCallerIsNotOne() throws Exception {
        BANK.stubFor(WireMock.get(BANK_PROFILE_URL).willReturn(okJson(BankJson.profile(CLIENT_ID, ACCOUNT))));

        mockMvc.perform(get(PROFILE_URL).header(HeaderNames.REQUEST_ID, "request-17")).andExpect(status().isOk());
        mockMvc.perform(get(PROFILE_URL)).andExpect(status().isOk());

        BANK.verify(2, getRequestedFor(urlEqualTo(BANK_PROFILE_URL))
                .withHeader(HeaderNames.REQUEST_ID, matching(UUID_PATTERN)));
    }

    @Test
    void keepsTheInternalHeadersAwayFromTheBank() throws Exception {
        BANK.stubFor(WireMock.get(BANK_PROFILE_URL).willReturn(okJson(BankJson.profile(CLIENT_ID, ACCOUNT))));

        mockMvc.perform(get(PROFILE_URL)
                        .header(HeaderNames.CLIENT_ID, CLIENT_ID)
                        .header(HeaderNames.USER_ID, USER_ID)
                        .header(HeaderNames.CHAT_ID, "chat-17"))
                .andExpect(status().isOk());

        LoggedRequest request = BANK.findAll(getRequestedFor(urlEqualTo(BANK_PROFILE_URL))).getFirst();
        assertThat(request.containsHeader(HeaderNames.CLIENT_ID)).isFalse();
        assertThat(request.containsHeader(HeaderNames.USER_ID)).isFalse();
        assertThat(request.containsHeader(HeaderNames.CHAT_ID)).isFalse();
        assertThat(request.containsHeader(HeaderNames.IDEMPOTENCY_KEY)).isFalse();
    }

    @Test
    void rejectsAClientIdThatIsNotANumberWithoutCallingTheBank() throws Exception {
        mockMvc.perform(get("/internal/v1/clients/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));

        assertThat(BANK.getAllServeEvents()).isEmpty();
    }
}
