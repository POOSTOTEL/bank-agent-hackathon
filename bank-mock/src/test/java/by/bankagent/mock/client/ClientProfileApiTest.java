package by.bankagent.mock.client;

import static by.bankagent.mock.support.BankRequests.REQUEST_ID;
import static by.bankagent.mock.support.BankRequests.REQUEST_ID_HEADER;
import static by.bankagent.mock.support.BankRequests.asClient;
import static by.bankagent.mock.support.BankRequests.asService;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import by.bankagent.mock.support.BankMockTest;
import by.bankagent.mock.support.BankRequests;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

@BankMockTest
class ClientProfileApiTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void returnsProfileWithAccountsOfExistingClient() throws Exception {
        mvc.perform(asService(get("/api/v1/clients/2000000020")))
                .andExpect(status().isOk())
                .andExpect(header().string(REQUEST_ID_HEADER, REQUEST_ID))
                .andExpect(jsonPath("$.id").value(2000000020L))
                .andExpect(jsonPath("$.name").value("Индивидуальный предприниматель Васин Александр Сергеевич"))
                .andExpect(jsonPath("$.unp").value("791006979"))
                .andExpect(jsonPath("$.branch.id").value(57))
                .andExpect(jsonPath("$.branch.bic").value("BPSBBY2X"))
                .andExpect(jsonPath("$.branch.nameBic").value("ОАО 'СБЕР БАНК' Г.МИНСК"))
                .andExpect(jsonPath("$.type.id").value(2))
                .andExpect(jsonPath("$.type.nameShort").value("ИП"))
                .andExpect(jsonPath("$.type.description").value("Индивидуальный предприниматель"))
                .andExpect(jsonPath("$.lawAddress.address").value("Минская ул. 3\n"))
                .andExpect(jsonPath("$.lawAddress.country").value("БЕЛАРУСЬ"))
                .andExpect(jsonPath("$.lawAddress.region").value("Минская"))
                .andExpect(jsonPath("$.lawAddress.zip").value("220033"))
                .andExpect(jsonPath("$.contacts.chiefName").value("Васин Анатолий Константинович"))
                .andExpect(jsonPath("$.contacts.chiefPhone").value("375331214152"))
                .andExpect(jsonPath("$.accounts",
                        contains("BY02BPSB30121962750139330010", "BY03BPSB30121692710539330020")));
    }

    @Test
    void keepsNullFieldsAndEmptyAccountsExactlyAsInBankData() throws Exception {
        mvc.perform(asService(get("/api/v1/clients/2000000024")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type.id").value(nullValue()))
                .andExpect(jsonPath("$.type.nameShort").value("ИП"))
                .andExpect(jsonPath("$.accounts", empty()));
    }

    @Test
    void answersNotFoundInStandardErrorFormatForUnknownClient() throws Exception {
        mvc.perform(asService(get("/api/v1/clients/2000000099")))
                .andExpect(status().isNotFound())
                .andExpect(header().string(REQUEST_ID_HEADER, REQUEST_ID))
                .andExpect(jsonPath("$.timestamp").value("2026-12-01T09:00:00Z"))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("Клиент с id=2000000099 не найден"))
                .andExpect(jsonPath("$.path").value("/api/v1/clients/2000000099"));
    }

    @Test
    void rejectsNonNumericClientId() throws Exception {
        mvc.perform(asService(get("/api/v1/clients/abc")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Некорректное значение параметра id: abc"));
    }

    @Test
    void rejectsRequestWithoutAuthorizationHeader() throws Exception {
        mvc.perform(get("/api/v1/clients/2000000020").header(REQUEST_ID_HEADER, REQUEST_ID))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("Токен авторизации отсутствует, невалиден или истек"));
    }

    @Test
    void rejectsAuthorizationThatIsNotBearerToken() throws Exception {
        mvc.perform(get("/api/v1/clients/2000000020")
                        .header(HttpHeaders.AUTHORIZATION, "Basic dXNlcjpwYXNz")
                        .header(REQUEST_ID_HEADER, REQUEST_ID))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsBearerPrefixWithoutToken() throws Exception {
        mvc.perform(get("/api/v1/clients/2000000020")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer ")
                        .header(REQUEST_ID_HEADER, REQUEST_ID))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsRequestWithoutRequestId() throws Exception {
        mvc.perform(get("/api/v1/clients/2000000020").header(HttpHeaders.AUTHORIZATION, "Bearer token"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("Отсутствует или некорректен обязательный заголовок X-Request-ID"));
    }

    @Test
    void rejectsRequestIdThatIsNotUuid() throws Exception {
        mvc.perform(get("/api/v1/clients/2000000020")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer token")
                        .header(REQUEST_ID_HEADER, "not-a-uuid"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void forbidsReadingProfileOfAnotherClient() throws Exception {
        mvc.perform(asClient(2000000021L, get("/api/v1/clients/2000000020")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.message").value("Недостаточно прав доступа к данным клиента id=2000000020"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "opaque-token",
            "header.!!!.signature",
            "header.bm90LWpzb24.signature",
            "header.eyJjbGllbnRJZCI6ImFiYyJ9.signature",
            "header.eyJzdWIiOiJ1c2VyIn0.signature"
    })
    void treatsTokenWithoutNumericClientClaimAsUnrestricted(String token) throws Exception {
        mvc.perform(get("/api/v1/clients/2000000020")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(REQUEST_ID_HEADER, REQUEST_ID))
                .andExpect(status().isOk());
    }

    @Test
    void readsClientClaimFromTokenWithoutSignaturePart() throws Exception {
        String unsignedToken = BankRequests.tokenOf(2000000021L).replace(".signature", "");

        mvc.perform(get("/api/v1/clients/2000000020")
                        .header(HttpHeaders.AUTHORIZATION, unsignedToken)
                        .header(REQUEST_ID_HEADER, REQUEST_ID))
                .andExpect(status().isForbidden());
    }

    @Test
    void answersNotFoundInStandardErrorFormatForUnknownPath() throws Exception {
        mvc.perform(asService(get("/api/v1/unknown")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("Not Found"))
                .andExpect(jsonPath("$.path").value("/api/v1/unknown"));
    }

    @Test
    void allowsClientToReadOwnProfile() throws Exception {
        mvc.perform(asClient(2000000020L, get("/api/v1/clients/2000000020")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(2000000020L));
    }
}
