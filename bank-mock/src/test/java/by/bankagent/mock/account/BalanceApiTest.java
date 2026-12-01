package by.bankagent.mock.account;

import static by.bankagent.mock.support.BankRequests.REQUEST_ID;
import static by.bankagent.mock.support.BankRequests.REQUEST_ID_HEADER;
import static by.bankagent.mock.support.BankRequests.asClient;
import static by.bankagent.mock.support.BankRequests.asService;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import by.bankagent.mock.support.BankMockTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

@BankMockTest
class BalanceApiTest {

    private static final String SHARED_ACCOUNT = "BY02BPSB30121962750139330010";

    @Autowired
    private MockMvc mvc;

    @Test
    void returnsBalanceAsDecimalStringWithCurrency() throws Exception {
        mvc.perform(asService(get("/api/v1/accounts/BY65BPSB30121926726139330221/balance")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountNumber").value("BY65BPSB30121926726139330221"))
                .andExpect(jsonPath("$.clientId").value(2000000023L))
                .andExpect(jsonPath("$.currency.code").value("933"))
                .andExpect(jsonPath("$.currency.alphaCode").value("BYN"))
                .andExpect(jsonPath("$.balance").value("11040.00"));
    }

    @Test
    void resolvesAccountSharedByTwoClientsUsingClientFromToken() throws Exception {
        mvc.perform(asClient(2000000030L, get("/api/v1/accounts/" + SHARED_ACCOUNT + "/balance")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clientId").value(2000000030L))
                .andExpect(jsonPath("$.balance").value("118450.00"));
    }

    @Test
    void returnsFirstOwnerOfSharedAccountWhenTokenCarriesNoClient() throws Exception {
        mvc.perform(asService(get("/api/v1/accounts/" + SHARED_ACCOUNT + "/balance")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clientId").value(2000000020L))
                .andExpect(jsonPath("$.balance").value("24950.00"));
    }

    @Test
    void answersNotFoundInBalanceErrorFormatForUnknownAccount() throws Exception {
        mvc.perform(asService(get("/api/v1/accounts/BY11BPSB30120000000000000000/balance")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.timestamp").value("2026-12-01T12:00:00+03:00"))
                .andExpect(jsonPath("$.requestId").value(REQUEST_ID))
                .andExpect(jsonPath("$.error.code").value("ACCOUNT_NOT_FOUND"))
                .andExpect(jsonPath("$.error.message").value("Счет BY11BPSB30120000000000000000 не найден"))
                .andExpect(jsonPath("$.status").doesNotExist());
    }

    @Test
    void rejectsAccountNumberThatIsNotBelarusianIban() throws Exception {
        mvc.perform(asService(get("/api/v1/accounts/DE02BPSB30121962750139330010/balance")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_ACCOUNT_NUMBER"))
                .andExpect(jsonPath("$.error.message")
                        .value("Некорректный формат номера счета DE02BPSB30121962750139330010"));
    }

    @Test
    void forbidsReadingBalanceOfAccountOwnedOnlyByAnotherClient() throws Exception {
        mvc.perform(asClient(2000000021L, get("/api/v1/accounts/BY65BPSB30121926726139330221/balance")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("ACCESS_DENIED"))
                .andExpect(jsonPath("$.error.message")
                        .value("Счет BY65BPSB30121926726139330221 принадлежит другому клиенту"));
    }

    @Test
    void reportsMissingTokenInBalanceErrorFormat() throws Exception {
        mvc.perform(get("/api/v1/accounts/" + SHARED_ACCOUNT + "/balance").header(REQUEST_ID_HEADER, REQUEST_ID))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.requestId").value(REQUEST_ID));
    }

    @Test
    void reportsMissingRequestIdWithNullRequestIdField() throws Exception {
        mvc.perform(get("/api/v1/accounts/" + SHARED_ACCOUNT + "/balance")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer token"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.requestId").value(nullValue()));
    }
}
