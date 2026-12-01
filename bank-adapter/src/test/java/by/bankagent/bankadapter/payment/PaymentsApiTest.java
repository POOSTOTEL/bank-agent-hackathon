package by.bankagent.bankadapter.payment;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PaymentsApiTest extends BankAdapterApiTest {

    private static final String PAYMENTS_URL = "/internal/v1/clients/" + CLIENT_ID + "/payments";
    private static final String BANK_DOCUMENTS_PATH = "/api/v1/clients/" + CLIENT_ID + "/documents";
    private static final long FIRST_ID = 20095192L;
    private static final int PAGE = 100;

    @Test
    void returnsTheDocumentsOfTheBankAsTypedPayments() throws Exception {
        stubPage(0, "[" + BankJson.executedDocument(FIRST_ID) + "]");

        mockMvc.perform(get(PAYMENTS_URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].documentId").value(FIRST_ID))
                .andExpect(jsonPath("$.items[0].status").value("EXECUTED"))
                .andExpect(jsonPath("$.items[0].statusDescription").value(nullValue()))
                .andExpect(jsonPath("$.items[0].documentDate").value("2026-06-04"))
                .andExpect(jsonPath("$.items[0].documentNumber").value("2026001"))
                .andExpect(jsonPath("$.items[0].amount").value("1450.00"))
                .andExpect(jsonPath("$.items[0].currency").value("BYN"))
                .andExpect(jsonPath("$.items[0].purpose").value("Арендная плата за июнь 2026 г."))
                .andExpect(jsonPath("$.items[0].payerAccount").value("BY23BPSB30121962750139330010"))
                .andExpect(jsonPath("$.items[0].payerUnp").value("791006979"))
                .andExpect(jsonPath("$.items[0].recipientName").value("ООО Бизнес-центр Меридиан"))
                .andExpect(jsonPath("$.items[0].recipientUnp").value("200000116"))
                .andExpect(jsonPath("$.items[0].recipientAccount").value("BY42BPSB30121962750139500000"))
                .andExpect(jsonPath("$.items[0].recipientBankName").value("ОАО 'СБЕР БАНК' Г.МИНСК"))
                .andExpect(jsonPath("$.items[0].recipientBankBic").value("BPSBBY2X"))
                .andExpect(jsonPath("$.items[0].recipientBankCountryCode").value("112"))
                .andExpect(jsonPath("$.items[0].paymentType").value("1"))
                .andExpect(jsonPath("$.items[0].paymentUrgency").value("21"))
                .andExpect(jsonPath("$.items[0].chargesType").value("1"))
                .andExpect(jsonPath("$.items[0].reference").value("IFT0000020095192"))
                .andExpect(jsonPath("$.items[0].receivedAt").value("2026-06-04T13:22:14Z"))
                .andExpect(jsonPath("$.items[0].executedAt").value("2026-06-04T13:25:13Z"))
                .andExpect(jsonPath("$.items[0].favorite").value(false))
                .andExpect(jsonPath("$.items[0].createdByUserId").value(USER_ID));
    }

    @Test
    void readsEveryPageUntilOneIsNotFull() throws Exception {
        stubPage(0, BankJson.executedDocuments(FIRST_ID, PAGE));
        stubPage(PAGE, BankJson.executedDocuments(FIRST_ID + PAGE, PAGE));
        stubPage(2 * PAGE, BankJson.executedDocuments(FIRST_ID + 2 * PAGE, 37));

        mockMvc.perform(get(PAYMENTS_URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(237)))
                .andExpect(jsonPath("$.items[0].documentId").value(FIRST_ID))
                .andExpect(jsonPath("$.items[99].documentId").value(FIRST_ID + 99))
                .andExpect(jsonPath("$.items[100].documentId").value(FIRST_ID + 100))
                .andExpect(jsonPath("$.items[236].documentId").value(FIRST_ID + 236));

        BANK.verify(3, getRequestedFor(urlPathEqualTo(BANK_DOCUMENTS_PATH))
                .withQueryParam("limit", equalTo("100"))
                .withQueryParam("docType", equalTo("PAYDOCBY")));
    }

    @Test
    void asksOneMorePageAfterAFullOneEvenIfItTurnsOutEmpty() throws Exception {
        stubPage(0, BankJson.executedDocuments(FIRST_ID, PAGE));
        stubPage(PAGE, "[]");

        mockMvc.perform(get(PAYMENTS_URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(PAGE)));

        BANK.verify(2, getRequestedFor(urlPathEqualTo(BANK_DOCUMENTS_PATH)));
    }

    @Test
    void asksASinglePageWhenItIsNotFull() throws Exception {
        stubPage(0, BankJson.executedDocuments(FIRST_ID, PAGE - 1));

        mockMvc.perform(get(PAYMENTS_URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(PAGE - 1)));

        BANK.verify(1, getRequestedFor(urlPathEqualTo(BANK_DOCUMENTS_PATH)));
    }

    @Test
    void returnsAnEmptyListWhenTheClientHasNoDocuments() throws Exception {
        stubPage(0, "[]");

        mockMvc.perform(get(PAYMENTS_URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", empty()));
    }

    @Test
    void passesTheFiltersOnToEveryPageInTheFormOfTheBank() throws Exception {
        stubPage(0, BankJson.executedDocuments(FIRST_ID, PAGE));
        stubPage(PAGE, "[]");

        mockMvc.perform(get(PAYMENTS_URL)
                        .param("dateFrom", "2026-06-01")
                        .param("dateTo", "2026-11-30")
                        .param("statusCode", "ACCEPTED")
                        .param("favorite", "true"))
                .andExpect(status().isOk());

        BANK.verify(2, getRequestedFor(urlPathEqualTo(BANK_DOCUMENTS_PATH))
                .withQueryParam("dateFrom", equalTo("2026-06-01"))
                .withQueryParam("dateTo", equalTo("2026-11-30"))
                .withQueryParam("statusId", equalTo("17020"))
                .withQueryParam("isFavorite", equalTo("true")));
    }

    @Test
    void sendsNoFilterTheCallerDidNotAsk() throws Exception {
        stubPage(0, "[]");

        mockMvc.perform(get(PAYMENTS_URL)).andExpect(status().isOk());

        BANK.verify(getRequestedFor(urlPathEqualTo(BANK_DOCUMENTS_PATH))
                .withQueryParam("dateFrom", absent())
                .withQueryParam("dateTo", absent())
                .withQueryParam("statusId", absent())
                .withQueryParam("isFavorite", absent())
                .withQueryParam("offset", equalTo("0")));
    }

    @Test
    void returnsADraftWithItsUnfilledRequisitesEmpty() throws Exception {
        stubPage(0, "[" + BankJson.document(FIRST_ID, 17001, "Черновик",
                "Не заполнены обязательные реквизиты: PAYMENT_PURPOSE, COMMON_COLUMNS_AMOUNT", true, """
                {"enumName": "COMMON_COLUMNS_CUSTOMER_UNP", "value": "791006979"},
                {"enumName": "COMMON_COLUMNS_CONTRAGENT", "value": "ООО Гамма"},
                {"enumName": "COMMON_COLUMNS_AMOUNT", "value": null}""") + "]");

        mockMvc.perform(get(PAYMENTS_URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].status").value("DRAFT"))
                .andExpect(jsonPath("$.items[0].statusDescription")
                        .value("Не заполнены обязательные реквизиты: PAYMENT_PURPOSE, COMMON_COLUMNS_AMOUNT"))
                .andExpect(jsonPath("$.items[0].recipientName").value("ООО Гамма"))
                .andExpect(jsonPath("$.items[0].amount").value(nullValue()))
                .andExpect(jsonPath("$.items[0].purpose").value(nullValue()))
                .andExpect(jsonPath("$.items[0].documentDate").value(nullValue()))
                .andExpect(jsonPath("$.items[0].reference").value(nullValue()))
                .andExpect(jsonPath("$.items[0].executedAt").value(nullValue()))
                .andExpect(jsonPath("$.items[0].favorite").value(true));
    }

    @ParameterizedTest
    @ValueSource(strings = {"SIGNED", "UNKNOWN", "17041"})
    void rejectsAStatusFilterTheBankHasNoCodeForWithoutCallingIt(String statusCode) throws Exception {
        mockMvc.perform(get(PAYMENTS_URL).param("statusCode", statusCode))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));

        assertThat(BANK.getAllServeEvents()).isEmpty();
    }

    @Test
    void findsASingleDocumentOnAnyPageOfTheList() throws Exception {
        stubPage(0, BankJson.executedDocuments(FIRST_ID, PAGE));
        stubPage(PAGE, BankJson.executedDocuments(FIRST_ID + PAGE, 5));
        long wanted = FIRST_ID + PAGE + 3;

        mockMvc.perform(get(PAYMENTS_URL + "/" + wanted))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documentId").value(wanted))
                .andExpect(jsonPath("$.amount").value("1450.00"))
                .andExpect(jsonPath("$.reference").value("IFT00000" + wanted));

        BANK.verify(2, getRequestedFor(urlPathEqualTo(BANK_DOCUMENTS_PATH))
                .withQueryParam("statusId", absent())
                .withQueryParam("dateFrom", absent()));
    }

    @Test
    void answersDocumentNotFoundWhenTheListHasNoSuchDocument() throws Exception {
        stubPage(0, BankJson.executedDocuments(FIRST_ID, 3));

        mockMvc.perform(get(PAYMENTS_URL + "/" + (FIRST_ID + 3)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("DOCUMENT_NOT_FOUND"))
                .andExpect(jsonPath("$.retryable").value(false))
                .andExpect(jsonPath("$.detail")
                        .value("Платёжный документ не найден. Уточните, какой платёж вы имеете в виду."));
    }

    @Test
    void answersClientNotFoundWhenTheBankDoesNotKnowTheClient() throws Exception {
        BANK.stubFor(WireMock.get(urlPathEqualTo(BANK_DOCUMENTS_PATH)).willReturn(aResponse().withStatus(404)
                .withBody(BankJson.error(404, "Клиент с id=2000000020 не найден"))));

        mockMvc.perform(get(PAYMENTS_URL + "/" + FIRST_ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CLIENT_NOT_FOUND"));
    }

    private static void stubPage(int offset, String documentsJson) {
        BANK.stubFor(WireMock.get(urlPathEqualTo(BANK_DOCUMENTS_PATH))
                .withQueryParam("offset", equalTo(Integer.toString(offset)))
                .willReturn(okJson(documentsJson)));
    }
}
