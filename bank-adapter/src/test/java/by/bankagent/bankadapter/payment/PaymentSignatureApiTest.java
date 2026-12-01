package by.bankagent.bankadapter.payment;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.stubbing.Scenario.STARTED;
import static org.assertj.core.api.Assertions.assertThat;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

class PaymentSignatureApiTest extends BankAdapterApiTest {

    private static final long DOCUMENT_ID = 20095400L;
    private static final String SIGNATURE_URL =
            "/internal/v1/clients/" + CLIENT_ID + "/payments/" + DOCUMENT_ID + "/signature";
    private static final String BANK_SIGN_URL =
            "/api/v1/clients/" + CLIENT_ID + "/documents/" + DOCUMENT_ID + "/sign";
    private static final String CALLER_KEY = "intent-17";
    private static final String OTP = "123456";

    @Test
    void signsTheDocumentWithTheOneTimePasswordOnBehalfOfTheUser() throws Exception {
        BANK.stubFor(WireMock.post(BANK_SIGN_URL).willReturn(okJson(acceptedDocument())));

        mockMvc.perform(signatureRequest(OTP))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documentId").value(DOCUMENT_ID))
                .andExpect(jsonPath("$.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.amount").value("1950.50"))
                .andExpect(jsonPath("$.receivedAt").value("2026-12-01T21:30:05Z"));

        BANK.verify(postRequestedFor(urlEqualTo(BANK_SIGN_URL))
                .withHeader(HeaderNames.IDEMPOTENCY_KEY, equalTo(bankKey(CALLER_KEY)))
                .withRequestBody(equalToJson("""
                        {"signerId": 30700047, "signType": "OTP_SMS", "signature": "123456"}""")));
    }

    /** A semicolon stands for the comma of the expected text: a comma would split the CSV column. */
    @ParameterizedTest
    @CsvSource({
            "422, SIGNATURE_REJECTED,      Банк не принял подпись. Проверьте код подтверждения и попробуйте ещё раз.",
            "409, DOCUMENT_STATE_CONFLICT, Документ в текущем статусе нельзя изменить или подписать.",
            "404, DOCUMENT_NOT_FOUND,      Платёжный документ не найден. Уточните; какой платёж вы имеете в виду.",
            "403, ACCESS_DENIED,           Нет доступа к этим данным.",
            "400, BANK_REJECTED_REQUEST,   Банк не принял запрос. Повтор не поможет: обратитесь в поддержку.",
    })
    void answersTheRefusalOfTheBankWithItsCodeAndDoesNotRepeatTheSignature(
            int bankStatus, String code, String detail) throws Exception {
        BANK.stubFor(WireMock.post(BANK_SIGN_URL).willReturn(aResponse().withStatus(bankStatus)
                .withBody(BankJson.error(bankStatus, "Отказ банка"))));

        mockMvc.perform(signatureRequest(OTP))
                .andExpect(status().is(expectedStatus(bankStatus)))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.retryable").value(false))
                .andExpect(jsonPath("$.detail").value(detail.replace(';', ',')));

        BANK.verify(1, postRequestedFor(urlEqualTo(BANK_SIGN_URL)));
    }

    @Test
    void repeatsTheSignatureWithTheSameIdempotencyKeyAfterAServerError() throws Exception {
        BANK.stubFor(WireMock.post(BANK_SIGN_URL).inScenario("flaky").whenScenarioStateIs(STARTED)
                .willReturn(aResponse().withStatus(500)).willSetStateTo("recovered"));
        BANK.stubFor(WireMock.post(BANK_SIGN_URL).inScenario("flaky").whenScenarioStateIs("recovered")
                .willReturn(okJson(acceptedDocument())));

        mockMvc.perform(signatureRequest(OTP))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));

        BANK.verify(2, postRequestedFor(urlEqualTo(BANK_SIGN_URL))
                .withHeader(HeaderNames.IDEMPOTENCY_KEY, equalTo(bankKey(CALLER_KEY))));
    }

    @Test
    void usesAnotherBankKeyForTheSignatureThanForTheDraftOfTheSameCaller() {
        String draftKey = UUID.nameUUIDFromBytes(
                (CLIENT_ID + ":DOCUMENT_CREATE:" + CALLER_KEY).getBytes(StandardCharsets.UTF_8)).toString();

        assertThat(bankKey(CALLER_KEY)).isNotEqualTo(draftKey);
    }

    @Test
    void rejectsAnEmptyPasswordAndMissingHeadersBeforeCallingTheBank() throws Exception {
        mockMvc.perform(signatureRequest(" "))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.violations[0].field").value("otp"));
        mockMvc.perform(post(SIGNATURE_URL).header(HeaderNames.USER_ID, USER_ID)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"otp\": \"123456\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
        mockMvc.perform(post(SIGNATURE_URL).header(HeaderNames.IDEMPOTENCY_KEY, CALLER_KEY)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"otp\": \"123456\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));

        assertThat(BANK.getAllServeEvents()).isEmpty();
    }

    private static int expectedStatus(int bankStatus) {
        return bankStatus == 400 ? 502 : bankStatus;
    }

    private static MockHttpServletRequestBuilder signatureRequest(String otp) {
        return post(SIGNATURE_URL)
                .header(HeaderNames.USER_ID, USER_ID)
                .header(HeaderNames.IDEMPOTENCY_KEY, CALLER_KEY)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"otp\": \"" + otp + "\"}");
    }

    private static String acceptedDocument() {
        return BankJson.document(DOCUMENT_ID, 17020, "Принят банком", null, false, """
                {"enumName": "COMMON_COLUMNS_AMOUNT", "value": "1950.50"},
                {"enumName": "COMMON_COLUMNS_DATE_RECEIVED", "value": "02.12.2026 00:30:05"}""");
    }

    private static String bankKey(String callerKey) {
        String name = CLIENT_ID + ":DOCUMENT_SIGN:" + callerKey;
        return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)).toString();
    }
}
