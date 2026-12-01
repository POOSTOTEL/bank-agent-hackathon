package by.bankagent.mock.document;

import static by.bankagent.mock.support.BankRequests.IDEMPOTENCY_KEY_HEADER;
import static by.bankagent.mock.support.BankRequests.asService;
import static by.bankagent.mock.support.BankRequests.withJson;
import static by.bankagent.mock.support.PaymentFlow.NEW_DRAFT;
import static by.bankagent.mock.support.PaymentFlow.OTP;
import static by.bankagent.mock.support.PaymentFlow.VASIN;
import static by.bankagent.mock.support.PaymentFlow.VASIN_ACCOUNT;
import static by.bankagent.mock.support.PaymentFlow.document;
import static by.bankagent.mock.support.PaymentFlow.documents;
import static by.bankagent.mock.support.PaymentFlow.in;
import static by.bankagent.mock.support.PaymentFlow.otpSignature;
import static by.bankagent.mock.support.PaymentFlow.requisites;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import by.bankagent.mock.MockState;
import by.bankagent.mock.support.BankMockTest;
import by.bankagent.mock.support.MutableClock;
import by.bankagent.mock.support.PaymentFlow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@BankMockTest
class SignApiTest {

    private static final String KEY = "f6a7b8c9-d0e1-2345-f012-456789012345";
    private static final String CERTIFICATE_SIGNATURE = "{\"signerId\": 30700047, \"postClientSignerId\": 1100000025, "
            + "\"signType\": \"%s\", \"signature\": \"MIIBgAYJKoZIhvcNAQcC\", \"certificateSerial\": \"4A1B2C3D4E5F6789\"}";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private MockState mockState;
    @Autowired
    private MutableClock clock;

    private PaymentFlow flow;
    private long ready;

    @BeforeEach
    void prepareDocumentReadyToSign() throws Exception {
        mockState.reset();
        clock.reset();
        flow = new PaymentFlow(mvc);
        ready = flow.readyToSign(VASIN, VASIN_ACCOUNT, "1250.00");
    }

    @Test
    void acceptsDocumentSignedWithOneTimePassword() throws Exception {
        flow.sign(VASIN, ready, otpSignature(OTP))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(ready))
                .andExpect(jsonPath("$.status.id").value(17020))
                .andExpect(jsonPath("$.status.name").value("Принят банком"))
                .andExpect(jsonPath("$.status.businessDescription").value(nullValue()))
                .andExpect(jsonPath("$.status.iconName").value("InProgress"))
                .andExpect(jsonPath("$.status.statusColor").value("#2B7DE9"))
                .andExpect(jsonPath("$.attributes", hasSize(17)))
                .andExpect(jsonPath("$.attributes[?(@.enumName=='COMMON_COLUMNS_DATE_RECEIVED')].value")
                        .value("01.12.2026 12:00:00"))
                .andExpect(jsonPath("$.attributes[?(@.enumName=='COMMON_COLUMNS_DATE_EXECUTION')]", empty()))
                .andExpect(jsonPath("$.attributes[?(@.enumName=='COMMON_COLUMNS_AMOUNT')].value").value("1250.00"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"GOS_ECP", "MOBILE_ECP"})
    void acceptsDocumentSignedWithCertificate(String signType) throws Exception {
        flow.sign(VASIN, ready, CERTIFICATE_SIGNATURE.formatted(signType))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status.id").value(17020));
    }

    @Test
    void keepsAcceptedStatusForLaterReads() throws Exception {
        flow.sign(VASIN, ready, otpSignature(OTP));

        flow.list(VASIN).andExpect(jsonPath(in(ready, "status.id")).value(17020));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
            "{\"signerId\": 30700047, \"signType\": \"FACE_ID\", \"signature\": \"123456\"}"
                    + "| Неизвестный тип подписи FACE_ID",
            "{\"signerId\": 30700047, \"signType\": \"OTP_SMS\"}"
                    + "| Некорректное тело запроса: поле signature обязательно",
            "{\"signerId\": 30700047, \"signType\": \"OTP_SMS\", \"signature\": \" \"}"
                    + "| Некорректное тело запроса: поле signature обязательно",
            "{\"signType\": \"OTP_SMS\", \"signature\": \"123456\"}"
                    + "| Некорректное тело запроса: поле signerId обязательно",
            "{\"signerId\": 30700047, \"signature\": \"123456\"}"
                    + "| Некорректное тело запроса: поле signType обязательно",
            "{\"signerId\": 30700047, \"signType\": \"GOS_ECP\", \"signature\": \"MIIBgAYJ\"}"
                    + "| Поле certificateSerial обязательно для типа подписи GOS_ECP",
            "{\"signerId\": 30700047, \"signType\": \"MOBILE_ECP\", \"signature\": \"MIIBgAYJ\","
                    + " \"certificateSerial\": \" \"}"
                    + "| Поле certificateSerial обязательно для типа подписи MOBILE_ECP",
            "{\"signerId\": 30700047, \"signType\": \"GOS_ECP\", \"signature\": \"не base64!\","
                    + " \"certificateSerial\": \"4A1B\"}"
                    + "| Поле signature должно быть в кодировке Base64"
    })
    void rejectsMalformedSignRequest(String body, String message) throws Exception {
        flow.sign(VASIN, ready, body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(message));

        flow.list(VASIN).andExpect(jsonPath(in(ready, "status.id")).value(17010));
    }

    @Test
    void rejectsRequestWithoutIdempotencyKey() throws Exception {
        mvc.perform(asService(withJson(post(document(VASIN, ready) + "/sign"), otpSignature(OTP))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("Отсутствует или некорректен обязательный заголовок X-Idempotency-Key"));
    }

    @Test
    void rejectsWrongOneTimePasswordAndLeavesDocumentSignable() throws Exception {
        flow.sign(VASIN, ready, otpSignature("000000"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value("Неверный код подтверждения"));

        flow.sign(VASIN, ready, otpSignature(OTP)).andExpect(status().isOk());
    }

    @Test
    void forbidsSigningByUnknownUser() throws Exception {
        flow.sign(VASIN, ready, otpSignature(OTP).replace("30700047", "1"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message")
                        .value("У пользователя signerId=1 нет права подписи платежных документов"));
    }

    @Test
    void refusesToSignIncompleteDraft() throws Exception {
        flow.fill(VASIN, ready, requisites("PAYMENT_PURPOSE", null));

        flow.sign(VASIN, ready, otpSignature(OTP))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Документ id=" + ready + " не готов к подписанию: "
                        + "Не заполнены обязательные реквизиты: PAYMENT_PURPOSE"));
    }

    @Test
    void refusesToSignDocumentTwice() throws Exception {
        flow.sign(VASIN, ready, otpSignature(OTP)).andExpect(status().isOk());

        flow.sign(VASIN, ready, otpSignature(OTP))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Подписание невозможно: документ id=" + ready
                        + " находится в статусе 'Принят банком' (17020)"));
    }

    @Test
    void refusesToSignExecutedDocument() throws Exception {
        flow.sign(VASIN, 20095192L, otpSignature(OTP))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(startsWith("Подписание невозможно: документ id=20095192")));
    }

    @Test
    void refusesToEditDocumentAcceptedByBank() throws Exception {
        flow.sign(VASIN, ready, otpSignature(OTP));

        flow.fill(VASIN, ready, requisites("PAYMENT_PURPOSE", "Аванс"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Редактирование запрещено: документ id=" + ready
                        + " находится в статусе 'Принят банком' (17020)"));
    }

    @Test
    void replaysResponseWhenSameSignRequestIsRepeatedWithSameIdempotencyKey() throws Exception {
        for (int attempt = 0; attempt < 2; attempt++) {
            signWithKey(ready)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status.id").value(17020));
        }
    }

    @Test
    void rejectsReusedIdempotencyKeyWithDifferentSignRequest() throws Exception {
        long another = flow.readyToSign(VASIN, VASIN_ACCOUNT, "10.00");
        signWithKey(ready).andExpect(status().isOk());

        signWithKey(another)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Повторный запрос с тем же X-Idempotency-Key, но с отличными параметрами"));
    }

    @Test
    void keepsIdempotencyKeysOfDraftCreationAndSigningApart() throws Exception {
        mvc.perform(asService(withJson(post(documents(VASIN)), NEW_DRAFT)).header(IDEMPOTENCY_KEY_HEADER, KEY))
                .andExpect(status().isCreated());

        signWithKey(ready).andExpect(status().isOk());
    }

    @Test
    void answersNotFoundForUnknownDocument() throws Exception {
        flow.sign(VASIN, 99L, otpSignature(OTP))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Документ id=99 не найден у клиента id=2000000020"));
    }

    @Test
    void answersNotFoundWhenDocumentBelongsToAnotherClient() throws Exception {
        flow.sign(2000000021L, ready, otpSignature(OTP)).andExpect(status().isNotFound());
    }

    private ResultActions signWithKey(long documentId) throws Exception {
        return mvc.perform(asService(withJson(post(document(VASIN, documentId) + "/sign"), otpSignature(OTP)))
                .header(IDEMPOTENCY_KEY_HEADER, KEY));
    }
}
