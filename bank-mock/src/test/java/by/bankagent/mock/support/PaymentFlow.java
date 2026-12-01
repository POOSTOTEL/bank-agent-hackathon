package by.bankagent.mock.support;

import static by.bankagent.mock.support.BankRequests.asService;
import static by.bankagent.mock.support.BankRequests.idempotent;
import static by.bankagent.mock.support.BankRequests.withJson;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.StringJoiner;

import com.jayway.jsonpath.JsonPath;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Drives the payment scenario through the public API so that tests read as bank operations. */
public final class PaymentFlow {

    public static final long VASIN = 2000000020L;
    public static final String VASIN_ACCOUNT = "BY02BPSB30121962750139330010";
    public static final long USER = 30700047L;
    public static final String OTP = "123456";
    public static final String NEW_DRAFT = """
            {"docType": "PAYDOCBY", "serviceType": "INTERNET_CLIENT", "customerCreatorId": 30700047}""";

    private final MockMvc mvc;

    public PaymentFlow(MockMvc mvc) {
        this.mvc = mvc;
    }

    public static String documents(long clientId) {
        return "/api/v1/clients/" + clientId + "/documents";
    }

    public static String document(long clientId, long documentId) {
        return documents(clientId) + "/" + documentId;
    }

    /** Builds a PATCH body from alternating requisite names and values; a null value clears the requisite. */
    public static String requisites(String... namesAndValues) {
        StringJoiner attributes = new StringJoiner(",", "{\"attributes\":[", "]}");
        for (int i = 0; i < namesAndValues.length; i += 2) {
            String value = namesAndValues[i + 1];
            attributes.add("{\"enumName\":\"" + namesAndValues[i] + "\",\"value\":"
                    + (value == null ? "null" : "\"" + value + "\"") + "}");
        }
        return attributes.toString();
    }

    public static String completeRequisites(String payerAccount, String amount) {
        return requisites(
                "PAYMENT_TYPE", "1",
                "PAYMENT_PURPOSE", "Оплата по договору №15 от 20.11.2026",
                "PAYMENT_URGENCY", "21",
                "CHARGES_TYPE", "1",
                "COMMON_COLUMNS_DOC_NUMBER", "2026200",
                "COMMON_COLUMNS_CUSTOMER_ACCOUNT", payerAccount,
                "COMMON_COLUMNS_CONTRAGENT", "ООО Альфа",
                "COMMON_COLUMNS_CONTRAGENT_IDENTIFICATION_NUMBER", "200000101",
                "COMMON_COLUMNS_CONTRAGENT_ACCOUNT", "BY02BPSB30121962750139330000",
                "COMMON_COLUMNS_CONTRAGENT_BANK_BIC", "BPSBBY2X",
                "CONTRAGENT_BANK_NAME", "ОАО 'СБЕР БАНК' Г.МИНСК",
                "COMMON_COLUMNS_CONTRAGENT_BANK_COUNTRY_CODE", "112",
                "COMMON_COLUMNS_AMOUNT", amount);
    }

    public static String otpSignature(String code) {
        return "{\"signerId\": " + USER + ", \"signType\": \"OTP_SMS\", \"signature\": \"" + code + "\"}";
    }

    public long createDraft(long clientId) throws Exception {
        String body = mvc.perform(idempotent(asService(withJson(post(documents(clientId)), NEW_DRAFT))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    public ResultActions fill(long clientId, long documentId, String body) throws Exception {
        return mvc.perform(asService(withJson(patch(document(clientId, documentId)), body)));
    }

    public long readyToSign(long clientId, String payerAccount, String amount) throws Exception {
        long documentId = createDraft(clientId);
        fill(clientId, documentId, completeRequisites(payerAccount, amount)).andExpect(status().isOk());
        return documentId;
    }

    public ResultActions sign(long clientId, long documentId, String body) throws Exception {
        return mvc.perform(idempotent(asService(withJson(post(document(clientId, documentId) + "/sign"), body))));
    }

    public long accepted(long clientId, String payerAccount, String amount) throws Exception {
        long documentId = readyToSign(clientId, payerAccount, amount);
        sign(clientId, documentId, otpSignature(OTP)).andExpect(status().isOk());
        return documentId;
    }

    /** Lists documents of the client: the API has no method that returns a single document by id. */
    public ResultActions list(long clientId) throws Exception {
        return mvc.perform(asService(get(documents(clientId)).param("limit", "100"))).andExpect(status().isOk());
    }

    /** JSON path of a field of the given document inside the list response. */
    public static String in(long documentId, String field) {
        return "$[?(@.id==" + documentId + ")]." + field;
    }

    public static String requisite(long documentId, String name) {
        return "$[?(@.id==" + documentId + ")].attributes[?(@.enumName=='" + name + "')].value";
    }
}
