package by.bankagent.mock.document;

import static by.bankagent.mock.support.BankRequests.asClient;
import static by.bankagent.mock.support.BankRequests.asService;
import static by.bankagent.mock.support.BankRequests.withJson;
import static by.bankagent.mock.support.PaymentFlow.VASIN;
import static by.bankagent.mock.support.PaymentFlow.VASIN_ACCOUNT;
import static by.bankagent.mock.support.PaymentFlow.completeRequisites;
import static by.bankagent.mock.support.PaymentFlow.document;
import static by.bankagent.mock.support.PaymentFlow.in;
import static by.bankagent.mock.support.PaymentFlow.requisite;
import static by.bankagent.mock.support.PaymentFlow.requisites;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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

@BankMockTest
class DraftFillApiTest {

    private static final String AMOUNT = "COMMON_COLUMNS_AMOUNT";
    private static final String PURPOSE = "PAYMENT_PURPOSE";
    private static final String INVALID_AMOUNT =
            "Сумма платежа должна быть положительным числом с двумя знаками после точки";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private MockState mockState;
    @Autowired
    private MutableClock clock;

    private PaymentFlow flow;
    private long draft;

    @BeforeEach
    void createDraft() throws Exception {
        mockState.reset();
        clock.reset();
        flow = new PaymentFlow(mvc);
        draft = flow.createDraft(VASIN);
    }

    @Test
    void savesAllRequisitesAndMakesDocumentReadyToSign() throws Exception {
        flow.fill(VASIN, draft, completeRequisites(VASIN_ACCOUNT, "1250.00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(draft))
                .andExpect(jsonPath("$.docType").value("PAYDOCBY"))
                .andExpect(jsonPath("$.attributes", hasSize(16)))
                .andExpect(jsonPath("$.attributes[?(@.enumName=='COMMON_COLUMNS_AMOUNT')].value").value("1250.00"))
                .andExpect(jsonPath("$.attributes[?(@.enumName=='PAYMENT_PURPOSE')].value")
                        .value("Оплата по договору №15 от 20.11.2026"))
                .andExpect(jsonPath("$.attributes[?(@.enumName=='COMMON_COLUMNS_CUSTOMER_UNP')].value")
                        .value("791006979"))
                .andExpect(jsonPath("$.status.id").value(17010))
                .andExpect(jsonPath("$.status.name").value("Готов к подписанию"))
                .andExpect(jsonPath("$.status.businessDescription").value(nullValue()))
                .andExpect(jsonPath("$.status.iconName").value("InProgress"))
                .andExpect(jsonPath("$.status.statusColor").value("#F5A623"))
                .andExpect(jsonPath("$.customerCreatorId").value(30700047))
                .andExpect(jsonPath("$.serviceType").value("INTERNET_CLIENT"))
                .andExpect(jsonPath("$.isFavorite").value(false));
    }

    @Test
    void keepsDraftStatusAndNamesMissingRequisitesWhenPartlyFilled() throws Exception {
        flow.fill(VASIN, draft, completeRequisites(VASIN_ACCOUNT, "1250.00"));

        flow.fill(VASIN, draft, requisites(PURPOSE, null, AMOUNT, null))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status.id").value(17001))
                .andExpect(jsonPath("$.status.businessDescription")
                        .value("Не заполнены обязательные реквизиты: PAYMENT_PURPOSE, COMMON_COLUMNS_AMOUNT"));
    }

    @Test
    void mergesRequisitesOfSuccessiveRequests() throws Exception {
        flow.fill(VASIN, draft, completeRequisites(VASIN_ACCOUNT, "1250.00")
                        .replace("{\"enumName\":\"PAYMENT_TYPE\",\"value\":\"1\"},", ""))
                .andExpect(jsonPath("$.status.id").value(17001));

        flow.fill(VASIN, draft, requisites("PAYMENT_TYPE", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status.id").value(17010))
                .andExpect(jsonPath("$.attributes", hasSize(16)));
    }

    @Test
    void overwritesRequisiteOfDocumentThatIsReadyToSign() throws Exception {
        flow.fill(VASIN, draft, completeRequisites(VASIN_ACCOUNT, "1250.00"));

        flow.fill(VASIN, draft, requisites(AMOUNT, "99.90"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status.id").value(17010))
                .andExpect(jsonPath("$.attributes[?(@.enumName=='COMMON_COLUMNS_AMOUNT')].value").value("99.90"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "\"\""})
    void clearsRequisiteAndReturnsDocumentToDraft(String emptyValue) throws Exception {
        flow.fill(VASIN, draft, completeRequisites(VASIN_ACCOUNT, "1250.00"));

        flow.fill(VASIN, draft, "{\"attributes\":[{\"enumName\":\"PAYMENT_PURPOSE\",\"value\":" + emptyValue + "}]}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status.id").value(17001))
                .andExpect(jsonPath("$.status.businessDescription")
                        .value("Не заполнены обязательные реквизиты: PAYMENT_PURPOSE"))
                .andExpect(jsonPath("$.attributes", hasSize(15)))
                .andExpect(jsonPath("$.attributes[?(@.enumName=='PAYMENT_PURPOSE')]", empty()));
    }

    @Test
    void acceptsEmptyRequisiteList() throws Exception {
        flow.fill(VASIN, draft, "{\"attributes\":[]}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status.id").value(17001));
    }

    @Test
    void updatesFavoriteFlagAndKeepsItWhenOmitted() throws Exception {
        flow.fill(VASIN, draft, "{\"isFavorite\": true, \"attributes\": []}")
                .andExpect(jsonPath("$.isFavorite").value(true));
        flow.fill(VASIN, draft, requisites(PURPOSE, "Аванс"))
                .andExpect(jsonPath("$.isFavorite").value(true));
        flow.fill(VASIN, draft, "{\"isFavorite\": false, \"attributes\": []}")
                .andExpect(jsonPath("$.isFavorite").value(false));
    }

    @Test
    void persistsRequisitesForLaterReads() throws Exception {
        flow.fill(VASIN, draft, requisites(PURPOSE, "Аванс"));

        flow.list(VASIN)
                .andExpect(jsonPath(requisite(draft, PURPOSE)).value("Аванс"))
                .andExpect(jsonPath(in(draft, "status.id")).value(17001));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
            "{\"attributes\":[{\"enumName\":\"PAYMENT_PURPOSE\",\"value\":\"a\"},"
                    + "{\"enumName\":\"PAYMENT_PURPOSE\",\"value\":\"b\"}]}"
                    + "| Реквизит PAYMENT_PURPOSE передан более одного раза",
            "{\"attributes\":[{\"enumName\":\"COMMON_COLUMNS_CUSTOMER_UNP\",\"value\":\"100000000\"}]}"
                    + "| Реквизит COMMON_COLUMNS_CUSTOMER_UNP доступен только для чтения",
            "{\"attributes\":[{\"enumName\":\"COMMON_COLUMNS_DOC_REFERENCE\",\"value\":null}]}"
                    + "| Реквизит COMMON_COLUMNS_DOC_REFERENCE доступен только для чтения",
            "{\"attributes\":[{\"enumName\":\"PAYMENT_COLOR\",\"value\":\"red\"}]}"
                    + "| Неизвестный реквизит PAYMENT_COLOR",
            "{\"attributes\":[{\"value\":\"red\"}]}"
                    + "| Некорректное тело запроса: поле attributes[0].enumName обязательно",
            "{\"isFavorite\": true}"
                    + "| Некорректное тело запроса: поле attributes обязательно"
    })
    void rejectsMalformedRequisiteList(String body, String message) throws Exception {
        flow.fill(VASIN, draft, body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(message));
    }

    @ParameterizedTest
    @ValueSource(strings = {"-5.00", "0.00", "12,50", "100", "1.5", "1.234", "сто", "+5.00", " 5.00"})
    void rejectsAmountThatIsNotPositiveDecimalWithTwoFractionDigits(String amount) throws Exception {
        flow.fill(VASIN, draft, requisites(AMOUNT, amount))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.error").value("Unprocessable Entity"))
                .andExpect(jsonPath("$.message").value(INVALID_AMOUNT));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "COMMON_COLUMNS_CUSTOMER_ACCOUNT | BY02BPSB3012 "
                    + "| Некорректный IBAN в реквизите COMMON_COLUMNS_CUSTOMER_ACCOUNT",
            "COMMON_COLUMNS_CONTRAGENT_ACCOUNT | DE02BPSB30121962750139330000 "
                    + "| Некорректный IBAN в реквизите COMMON_COLUMNS_CONTRAGENT_ACCOUNT",
            "COMMON_COLUMNS_CUSTOMER_ACCOUNT | BY65BPSB30121926726139330221 "
                    + "| Счет списания BY65BPSB30121926726139330221 не принадлежит клиенту id=2000000020",
            "COMMON_COLUMNS_DOC_DATE | 2026-12-01 | Некорректная дата документа, ожидается формат ДД.ММ.ГГГГ",
            "COMMON_COLUMNS_DOC_DATE | 31.02.2026 | Некорректная дата документа, ожидается формат ДД.ММ.ГГГГ",
            "COMMON_COLUMNS_CUSTOMER_CURRENCY_CODE | 840 | Документ PAYDOCBY оформляется только в валюте 933 (BYN)",
            "COMMON_COLUMNS_CONTRAGENT_BANK_BIC | bpsbby2x | Некорректный БИК банка получателя",
            "COMMON_COLUMNS_CONTRAGENT_BANK_BIC | BPSBBY2 | Некорректный БИК банка получателя",
            "COMMON_COLUMNS_CONTRAGENT_BANK_BIC | BPSBBY2XXXXX | Некорректный БИК банка получателя",
            "COMMON_COLUMNS_CONTRAGENT_BANK_COUNTRY_CODE | BY | Некорректный код страны банка получателя",
            "COMMON_COLUMNS_CONTRAGENT_BANK_COUNTRY_CODE | 1120 | Некорректный код страны банка получателя"
    })
    void rejectsRequisiteValueThatFailsValidation(String name, String value, String message) throws Exception {
        flow.fill(VASIN, draft, requisites(name, value))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message").value(message));
    }

    @ParameterizedTest
    @CsvSource({
            "COMMON_COLUMNS_AMOUNT, 0.01",
            "COMMON_COLUMNS_DOC_DATE, 29.02.2028",
            "COMMON_COLUMNS_CUSTOMER_CURRENCY_CODE, 933",
            "COMMON_COLUMNS_CONTRAGENT_BANK_BIC, AKBBBY2XXXX",
            "COMMON_COLUMNS_CONTRAGENT_BANK_COUNTRY_CODE, 643",
            "COMMON_COLUMNS_CONTRAGENT_ACCOUNT, BY86AKBB30120000012340000000"
    })
    void acceptsBoundaryRequisiteValue(String name, String value) throws Exception {
        flow.fill(VASIN, draft, requisites(name, value))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.attributes[?(@.enumName=='" + name + "')].value").value(value));
    }

    @Test
    void savesNothingWhenOneRequisiteOfRequestIsInvalid() throws Exception {
        flow.fill(VASIN, draft, "{\"isFavorite\": true, \"attributes\": ["
                        + "{\"enumName\":\"PAYMENT_PURPOSE\",\"value\":\"Аванс\"},"
                        + "{\"enumName\":\"COMMON_COLUMNS_AMOUNT\",\"value\":\"-1.00\"}]}")
                .andExpect(status().isUnprocessableEntity());

        flow.list(VASIN)
                .andExpect(jsonPath(requisite(draft, PURPOSE), empty()))
                .andExpect(jsonPath(in(draft, "isFavorite")).value(false));
    }

    @ParameterizedTest
    @CsvSource({
            "2000000030, BY02BPSB30121962750139330010",
            "2000000030, BY12BPSB30121962750139330014"
    })
    void acceptsPayerAccountKnownFromBalanceOrFromProfile(long clientId, String account) throws Exception {
        long ownDraft = flow.createDraft(clientId);

        flow.fill(clientId, ownDraft, requisites("COMMON_COLUMNS_CUSTOMER_ACCOUNT", account))
                .andExpect(status().isOk());
    }

    @Test
    void answersNotFoundForUnknownDocument() throws Exception {
        flow.fill(VASIN, 99L, requisites(PURPOSE, "Аванс"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Документ id=99 не найден у клиента id=2000000020"));
    }

    @Test
    void answersNotFoundForDocumentOfAnotherClient() throws Exception {
        flow.fill(VASIN, 20095198L, requisites(PURPOSE, "Аванс"))
                .andExpect(status().isNotFound());
    }

    @Test
    void answersNotFoundForUnknownClient() throws Exception {
        flow.fill(2000000099L, draft, requisites(PURPOSE, "Аванс"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Клиент с id=2000000099 не найден"));
    }

    @Test
    void refusesToEditExecutedDocument() throws Exception {
        flow.fill(VASIN, 20095192L, requisites(PURPOSE, "Аванс"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(
                        "Редактирование запрещено: документ id=20095192 находится в статусе 'Исполнен' (17041)"));
    }

    @Test
    void forbidsEditingDocumentOfAnotherClient() throws Exception {
        mvc.perform(asClient(2000000021L, withJson(patch(document(VASIN, draft)), requisites(PURPOSE, "Аванс"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void doesNotRequireIdempotencyKey() throws Exception {
        mvc.perform(asService(withJson(patch(document(VASIN, draft)), requisites(PURPOSE, "Аванс"))))
                .andExpect(status().isOk());
    }
}
