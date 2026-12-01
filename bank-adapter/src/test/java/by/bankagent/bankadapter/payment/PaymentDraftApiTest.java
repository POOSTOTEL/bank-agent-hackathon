package by.bankagent.bankadapter.payment;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.patchRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import by.bankagent.bankadapter.support.BankAdapterApiTest;
import by.bankagent.bankadapter.support.BankJson;
import by.bankagent.contracts.common.HeaderNames;
import com.github.tomakehurst.wiremock.client.WireMock;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class PaymentDraftApiTest extends BankAdapterApiTest {

    private static final String DRAFTS_URL = "/internal/v1/clients/" + CLIENT_ID + "/payment-drafts";
    private static final String BANK_DOCUMENTS_URL = "/api/v1/clients/" + CLIENT_ID + "/documents";
    private static final long DOCUMENT_ID = 20095400L;
    private static final String BANK_DOCUMENT_URL = BANK_DOCUMENTS_URL + "/" + DOCUMENT_ID;
    private static final String CALLER_KEY = "intent-17";

    private static final String MINIMAL_REQUEST = """
            {"payerAccount": "BY23BPSB30121962750139330010",
             "amount": "1950.5",
             "purpose": "Оплата по договору № 45 за товары",
             "recipient": {"name": "ООО Бета", "unp": "200000102", "account": "BY28BPSB30121962750118273645",
                           "bankName": "ОАО 'СБЕР БАНК' Г.МИНСК", "bankBic": "BPSBBY2X"}}""";

    @Test
    void createsADraftAndFillsItWithTheRequisitesAndTheTechnicalDefaults() throws Exception {
        stubCreated();
        stubFilled(readyDocument());

        mockMvc.perform(draftRequest(MINIMAL_REQUEST))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documentId").value(DOCUMENT_ID))
                .andExpect(jsonPath("$.status").value("READY_TO_SIGN"))
                .andExpect(jsonPath("$.amount").value("1950.50"))
                .andExpect(jsonPath("$.recipientAccount").value("BY28BPSB30121962750118273645"))
                .andExpect(jsonPath("$.createdByUserId").value(USER_ID));

        BANK.verify(postRequestedFor(urlEqualTo(BANK_DOCUMENTS_URL)).withRequestBody(equalToJson("""
                {"docType": "PAYDOCBY", "serviceType": "INTERNET_CLIENT", "customerCreatorId": 30700047}""")));
        BANK.verify(patchRequestedFor(urlEqualTo(BANK_DOCUMENT_URL)).withRequestBody(equalToJson("""
                {"attributes": [
                  {"enumName": "PAYMENT_TYPE", "value": "1"},
                  {"enumName": "PAYMENT_URGENCY", "value": "21"},
                  {"enumName": "CHARGES_TYPE", "value": "1"},
                  {"enumName": "COMMON_COLUMNS_DOC_DATE", "value": "%s"},
                  {"enumName": "COMMON_COLUMNS_DOC_NUMBER", "value": "20095400"},
                  {"enumName": "COMMON_COLUMNS_CUSTOMER_ACCOUNT", "value": "BY23BPSB30121962750139330010"},
                  {"enumName": "COMMON_COLUMNS_CUSTOMER_CURRENCY_CODE", "value": "933"},
                  {"enumName": "COMMON_COLUMNS_AMOUNT", "value": "1950.50"},
                  {"enumName": "PAYMENT_PURPOSE", "value": "Оплата по договору № 45 за товары"},
                  {"enumName": "COMMON_COLUMNS_CONTRAGENT", "value": "ООО Бета"},
                  {"enumName": "COMMON_COLUMNS_CONTRAGENT_IDENTIFICATION_NUMBER", "value": "200000102"},
                  {"enumName": "COMMON_COLUMNS_CONTRAGENT_ACCOUNT", "value": "BY28BPSB30121962750118273645"},
                  {"enumName": "CONTRAGENT_BANK_NAME", "value": "ОАО 'СБЕР БАНК' Г.МИНСК"},
                  {"enumName": "COMMON_COLUMNS_CONTRAGENT_BANK_BIC", "value": "BPSBBY2X"},
                  {"enumName": "COMMON_COLUMNS_CONTRAGENT_BANK_COUNTRY_CODE", "value": "112"}
                ]}""".formatted(TODAY_IN_BANK), true, false)));
    }

    @Test
    void prefersTheTechnicalRequisitesGivenByTheCaller() throws Exception {
        stubCreated();
        stubFilled(readyDocument());
        String request = """
                {"payerAccount": "BY23BPSB30121962750139330010", "amount": "10.00", "purpose": "Оплата",
                 "recipient": {"name": "ООО Бета", "unp": "200000102", "account": "BY28BPSB30121962750118273645",
                               "bankName": "Банк", "bankBic": "BPSBBY2X"},
                 "recipientBankCountryCode": "643", "documentNumber": "2026-77", "paymentType": "2",
                 "paymentUrgency": "13", "chargesType": "3"}""";

        mockMvc.perform(draftRequest(request)).andExpect(status().isOk());

        BANK.verify(patchRequestedFor(urlEqualTo(BANK_DOCUMENT_URL)).withRequestBody(equalToJson("""
                {"attributes": [
                  {"enumName": "PAYMENT_TYPE", "value": "2"},
                  {"enumName": "PAYMENT_URGENCY", "value": "13"},
                  {"enumName": "CHARGES_TYPE", "value": "3"},
                  {"enumName": "COMMON_COLUMNS_DOC_NUMBER", "value": "2026-77"},
                  {"enumName": "COMMON_COLUMNS_CONTRAGENT_BANK_COUNTRY_CODE", "value": "643"}
                ]}""", true, true)));
    }

    @Test
    void fallsBackToTheDefaultsForBlankTechnicalRequisites() throws Exception {
        stubCreated();
        stubFilled(readyDocument());
        String request = """
                {"payerAccount": "BY23BPSB30121962750139330010", "amount": "10.00", "purpose": "Оплата",
                 "recipient": {"name": "ООО Бета", "unp": "200000102", "account": "BY28BPSB30121962750118273645",
                               "bankName": "Банк", "bankBic": "BPSBBY2X"},
                 "documentNumber": " ", "paymentType": ""}""";

        mockMvc.perform(draftRequest(request)).andExpect(status().isOk());

        BANK.verify(patchRequestedFor(urlEqualTo(BANK_DOCUMENT_URL)).withRequestBody(equalToJson("""
                {"attributes": [
                  {"enumName": "PAYMENT_TYPE", "value": "1"},
                  {"enumName": "COMMON_COLUMNS_DOC_NUMBER", "value": "20095400"}
                ]}""", true, true)));
    }

    @Test
    void derivesTheSameBankIdempotencyKeyFromTheSameCallerKey() throws Exception {
        stubCreated();
        stubFilled(readyDocument());

        mockMvc.perform(draftRequest(MINIMAL_REQUEST)).andExpect(status().isOk());
        mockMvc.perform(draftRequest(MINIMAL_REQUEST)).andExpect(status().isOk());
        mockMvc.perform(post(DRAFTS_URL).header(HeaderNames.USER_ID, USER_ID)
                        .header(HeaderNames.IDEMPOTENCY_KEY, "intent-18")
                        .contentType(MediaType.APPLICATION_JSON).content(MINIMAL_REQUEST))
                .andExpect(status().isOk());

        BANK.verify(2, postRequestedFor(urlEqualTo(BANK_DOCUMENTS_URL))
                .withHeader(HeaderNames.IDEMPOTENCY_KEY, equalTo(bankKey("DOCUMENT_CREATE", CALLER_KEY))));
        BANK.verify(1, postRequestedFor(urlEqualTo(BANK_DOCUMENTS_URL))
                .withHeader(HeaderNames.IDEMPOTENCY_KEY, equalTo(bankKey("DOCUMENT_CREATE", "intent-18"))));
        assertThat(bankKey("DOCUMENT_CREATE", CALLER_KEY)).isNotEqualTo(bankKey("DOCUMENT_CREATE", "intent-18"));
    }

    @Test
    void answersRequisiteInvalidWithTheUnfilledRequisitesWhenTheDraftIsNotReady() throws Exception {
        stubCreated();
        stubFilled(BankJson.document(DOCUMENT_ID, 17001, "Черновик",
                "Не заполнены обязательные реквизиты: PAYMENT_PURPOSE, COMMON_COLUMNS_CONTRAGENT_ACCOUNT", false, """
                {"enumName": "PAYMENT_TYPE", "value": "1"},
                {"enumName": "PAYMENT_URGENCY", "value": "21"},
                {"enumName": "CHARGES_TYPE", "value": "1"},
                {"enumName": "COMMON_COLUMNS_DOC_DATE", "value": "02.12.2026"},
                {"enumName": "COMMON_COLUMNS_DOC_NUMBER", "value": "20095400"},
                {"enumName": "COMMON_COLUMNS_CUSTOMER_ACCOUNT", "value": "BY23BPSB30121962750139330010"},
                {"enumName": "COMMON_COLUMNS_CUSTOMER_CURRENCY_CODE", "value": "933"},
                {"enumName": "COMMON_COLUMNS_AMOUNT", "value": "1950.50"},
                {"enumName": "COMMON_COLUMNS_CONTRAGENT", "value": "ООО Бета"},
                {"enumName": "COMMON_COLUMNS_CONTRAGENT_IDENTIFICATION_NUMBER", "value": "200000102"},
                {"enumName": "CONTRAGENT_BANK_NAME", "value": "ОАО 'СБЕР БАНК' Г.МИНСК"},
                {"enumName": "COMMON_COLUMNS_CONTRAGENT_BANK_BIC", "value": "BPSBBY2X"},
                {"enumName": "COMMON_COLUMNS_CONTRAGENT_BANK_COUNTRY_CODE", "value": "112"}"""));

        mockMvc.perform(draftRequest(MINIMAL_REQUEST))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.code").value("REQUISITE_INVALID"))
                .andExpect(jsonPath("$.retryable").value(false))
                .andExpect(jsonPath("$.missingRequisites", contains("purpose", "recipientAccount")))
                .andExpect(jsonPath("$.detail").value("Банк не принял реквизиты платежа: Не заполнены обязательные "
                        + "реквизиты: PAYMENT_PURPOSE, COMMON_COLUMNS_CONTRAGENT_ACCOUNT. "
                        + "Проверьте реквизиты и подготовьте платёж заново."));
    }

    @Test
    void namesTheStatusOfTheBankWhenAnIncompleteDraftCarriesNoComment() throws Exception {
        stubCreated();
        stubFilled(BankJson.document(DOCUMENT_ID, 17001, "Черновик", null, false, ""));

        mockMvc.perform(draftRequest(MINIMAL_REQUEST).header(HttpHeaders.ACCEPT_LANGUAGE, "en"))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.code").value("REQUISITE_INVALID"))
                .andExpect(jsonPath("$.missingRequisites.length()").value(15))
                .andExpect(jsonPath("$.detail").value("The bank did not accept the payment requisites: Черновик. "
                        + "Check the requisites and prepare the payment again."));
    }

    @Test
    void answersRequisiteInvalidWithTheReasonOfTheBankWhenFillingIsRefused() throws Exception {
        stubCreated();
        BANK.stubFor(WireMock.patch(BANK_DOCUMENT_URL).willReturn(aResponse().withStatus(422)
                .withBody(BankJson.error(422, "Некорректный IBAN в реквизите COMMON_COLUMNS_CONTRAGENT_ACCOUNT"))));

        mockMvc.perform(draftRequest(MINIMAL_REQUEST))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.code").value("REQUISITE_INVALID"))
                .andExpect(jsonPath("$.detail").value("Банк не принял реквизиты платежа: Некорректный IBAN "
                        + "в реквизите COMMON_COLUMNS_CONTRAGENT_ACCOUNT. "
                        + "Проверьте реквизиты и подготовьте платёж заново."));

        BANK.verify(1, patchRequestedFor(urlEqualTo(BANK_DOCUMENT_URL)));
    }

    @Test
    void doesNotFillWhenTheBankRefusedToCreateTheDraft() throws Exception {
        BANK.stubFor(WireMock.post(BANK_DOCUMENTS_URL).willReturn(aResponse().withStatus(403)
                .withBody(BankJson.error(403, "Недостаточно прав доступа к данным клиента id=2000000020"))));

        mockMvc.perform(draftRequest(MINIMAL_REQUEST))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        BANK.verify(0, patchRequestedFor(urlEqualTo(BANK_DOCUMENT_URL)));
    }

    @Test
    void answersDocumentStateConflictWhenTheDraftCanNoLongerBeChanged() throws Exception {
        stubCreated();
        BANK.stubFor(WireMock.patch(BANK_DOCUMENT_URL).willReturn(aResponse().withStatus(409)
                .withBody(BankJson.error(409, "Редактирование запрещено"))));

        mockMvc.perform(draftRequest(MINIMAL_REQUEST))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DOCUMENT_STATE_CONFLICT"));
    }

    @Test
    void requiresTheIdempotencyKeyAndTheUserOfTheCaller() throws Exception {
        mockMvc.perform(post(DRAFTS_URL).header(HeaderNames.USER_ID, USER_ID)
                        .contentType(MediaType.APPLICATION_JSON).content(MINIMAL_REQUEST))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
        mockMvc.perform(post(DRAFTS_URL).header(HeaderNames.IDEMPOTENCY_KEY, CALLER_KEY)
                        .contentType(MediaType.APPLICATION_JSON).content(MINIMAL_REQUEST))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
        mockMvc.perform(post(DRAFTS_URL).header(HeaderNames.USER_ID, USER_ID)
                        .header(HeaderNames.IDEMPOTENCY_KEY, " ")
                        .contentType(MediaType.APPLICATION_JSON).content(MINIMAL_REQUEST))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));

        assertThat(BANK.getAllServeEvents()).isEmpty();
    }

    @Test
    void rejectsARequestWithoutMandatoryRequisitesBeforeCallingTheBank() throws Exception {
        String request = """
                {"payerAccount": "BY23BPSB30121962750139330010", "amount": "10.00", "purpose": " ",
                 "recipient": {"name": "ООО Бета", "unp": "200000102", "account": "",
                               "bankName": "Банк", "bankBic": "BPSBBY2X"}}""";

        mockMvc.perform(draftRequest(request))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.violations[*].field", containsInAnyOrder("purpose", "recipient.account")));

        assertThat(BANK.getAllServeEvents()).isEmpty();
    }

    @Test
    void rejectsAnAmountThatIsANumberInsteadOfADecimalString() throws Exception {
        String request = MINIMAL_REQUEST.replace("\"1950.5\"", "1950.5");

        mockMvc.perform(draftRequest(request))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));

        assertThat(BANK.getAllServeEvents()).isEmpty();
    }

    private static MockHttpServletRequestBuilder draftRequest(String body) {
        return post(DRAFTS_URL)
                .header(HeaderNames.USER_ID, USER_ID)
                .header(HeaderNames.IDEMPOTENCY_KEY, CALLER_KEY)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private static void stubCreated() {
        BANK.stubFor(WireMock.post(BANK_DOCUMENTS_URL).willReturn(aResponse().withStatus(201)
                .withHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .withHeader(HttpHeaders.LOCATION, BANK_DOCUMENT_URL)
                .withBody("{\"id\": " + DOCUMENT_ID + "}")));
    }

    private static void stubFilled(String documentJson) {
        BANK.stubFor(WireMock.patch(BANK_DOCUMENT_URL).willReturn(okJson(documentJson)));
    }

    private static String readyDocument() {
        return BankJson.document(DOCUMENT_ID, 17010, "Готов к подписанию", null, false, """
                {"enumName": "COMMON_COLUMNS_AMOUNT", "value": "1950.50"},
                {"enumName": "COMMON_COLUMNS_CONTRAGENT_ACCOUNT", "value": "BY28BPSB30121962750118273645"}""");
    }

    private static String bankKey(String operation, String callerKey) {
        String name = CLIENT_ID + ":" + operation + ":" + callerKey;
        return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)).toString();
    }
}
