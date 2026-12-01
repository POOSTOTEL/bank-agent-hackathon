package by.bankagent.bankadapter.counterparty;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import by.bankagent.bankadapter.support.BankAdapterApiTest;
import by.bankagent.bankadapter.support.BankJson;
import com.github.tomakehurst.wiremock.client.WireMock;
import org.junit.jupiter.api.Test;

class CounterpartiesApiTest extends BankAdapterApiTest {

    private static final String COUNTERPARTIES_URL = "/internal/v1/clients/" + CLIENT_ID + "/counterparties";
    private static final String BANK_COUNTERPARTIES_PATH = "/api/v1/clients/" + CLIENT_ID + "/counterparties";

    @Test
    void returnsTheDirectoryEntriesTyped() throws Exception {
        BANK.stubFor(WireMock.get(urlPathEqualTo(BANK_COUNTERPARTIES_PATH)).willReturn(okJson("""
                [{"counterparty_id": "CP-007", "name": "ООО АСТРА", "unp": "200000107",
                  "account": "BY86BPSB30121962750139370000", "bank": "ОАО 'СБЕР БАНК' Г.МИНСК", "bic": "BPSBBY2X"},
                 {"counterparty_id": "CP-016", "name": "ООО АСТРА", "unp": "200000107",
                  "account": "BY59BPSB30121962750139370001", "bank": null}]""")));

        mockMvc.perform(get(COUNTERPARTIES_URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.items[0].counterpartyId").value("CP-007"))
                .andExpect(jsonPath("$.items[0].name").value("ООО АСТРА"))
                .andExpect(jsonPath("$.items[0].unp").value("200000107"))
                .andExpect(jsonPath("$.items[0].account").value("BY86BPSB30121962750139370000"))
                .andExpect(jsonPath("$.items[0].bankName").value("ОАО 'СБЕР БАНК' Г.МИНСК"))
                .andExpect(jsonPath("$.items[0].bankBic").value("BPSBBY2X"))
                .andExpect(jsonPath("$.items[1].counterpartyId").value("CP-016"))
                .andExpect(jsonPath("$.items[1].account").value("BY59BPSB30121962750139370001"))
                .andExpect(jsonPath("$.items[1].bankName").value(nullValue()))
                .andExpect(jsonPath("$.items[1].bankBic").value(nullValue()));
    }

    @Test
    void passesTheNameAndUnpFiltersOnToTheBank() throws Exception {
        BANK.stubFor(WireMock.get(urlPathEqualTo(BANK_COUNTERPARTIES_PATH)).willReturn(okJson("[]")));

        mockMvc.perform(get(COUNTERPARTIES_URL).param("name", "Вектор Плюс").param("unp", "200000124"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", empty()));

        BANK.verify(getRequestedFor(urlPathEqualTo(BANK_COUNTERPARTIES_PATH))
                .withQueryParam("name", equalTo("Вектор Плюс"))
                .withQueryParam("unp", equalTo("200000124")));
    }

    @Test
    void sendsNoFilterTheCallerDidNotAsk() throws Exception {
        BANK.stubFor(WireMock.get(urlPathEqualTo(BANK_COUNTERPARTIES_PATH)).willReturn(okJson("[]")));

        mockMvc.perform(get(COUNTERPARTIES_URL)).andExpect(status().isOk());

        BANK.verify(getRequestedFor(urlPathEqualTo(BANK_COUNTERPARTIES_PATH))
                .withQueryParam("name", absent())
                .withQueryParam("unp", absent()));
    }

    @Test
    void answersClientNotFoundWhenTheBankDoesNotKnowTheClient() throws Exception {
        BANK.stubFor(WireMock.get(urlPathEqualTo(BANK_COUNTERPARTIES_PATH)).willReturn(aResponse().withStatus(404)
                .withBody(BankJson.error(404, "Клиент с id=2000000020 не найден"))));

        mockMvc.perform(get(COUNTERPARTIES_URL))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CLIENT_NOT_FOUND"));
    }
}
