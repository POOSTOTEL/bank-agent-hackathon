package by.bankagent.mock.document;

import static by.bankagent.mock.support.BankRequests.IDEMPOTENCY_KEY_HEADER;
import static by.bankagent.mock.support.BankRequests.REQUEST_ID;
import static by.bankagent.mock.support.BankRequests.REQUEST_ID_HEADER;
import static by.bankagent.mock.support.BankRequests.asService;
import static by.bankagent.mock.support.BankRequests.idempotent;
import static by.bankagent.mock.support.BankRequests.withJson;
import static by.bankagent.mock.support.PaymentFlow.NEW_DRAFT;
import static by.bankagent.mock.support.PaymentFlow.VASIN;
import static by.bankagent.mock.support.PaymentFlow.documents;
import static by.bankagent.mock.support.PaymentFlow.in;
import static by.bankagent.mock.support.PaymentFlow.requisite;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import by.bankagent.mock.MockState;
import by.bankagent.mock.support.BankMockTest;
import by.bankagent.mock.support.MutableClock;
import by.bankagent.mock.support.PaymentFlow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

@BankMockTest
class DraftCreationApiTest {

    private static final String KEY = "c3d4e5f6-a7b8-9012-cdef-123456789012";
    private static final String MISSING_REQUISITES = "Не заполнены обязательные реквизиты: PAYMENT_TYPE, "
            + "CONTRAGENT_BANK_NAME, PAYMENT_PURPOSE, PAYMENT_URGENCY, CHARGES_TYPE, COMMON_COLUMNS_DOC_NUMBER, "
            + "COMMON_COLUMNS_CUSTOMER_ACCOUNT, COMMON_COLUMNS_CONTRAGENT, "
            + "COMMON_COLUMNS_CONTRAGENT_IDENTIFICATION_NUMBER, COMMON_COLUMNS_CONTRAGENT_ACCOUNT, "
            + "COMMON_COLUMNS_CONTRAGENT_BANK_BIC, COMMON_COLUMNS_CONTRAGENT_BANK_COUNTRY_CODE, COMMON_COLUMNS_AMOUNT";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private MockState mockState;
    @Autowired
    private MutableClock clock;

    private PaymentFlow flow;

    @BeforeEach
    void startFromSeedData() {
        mockState.reset();
        clock.reset();
        flow = new PaymentFlow(mvc);
    }

    @Test
    void createsDraftAndReturnsItsLocation() throws Exception {
        mvc.perform(idempotent(asService(withJson(post(documents(VASIN)), NEW_DRAFT))))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/clients/2000000020/documents/20095222"))
                .andExpect(header().string(REQUEST_ID_HEADER, REQUEST_ID))
                .andExpect(jsonPath("$.id").value(20095222));
    }

    @Test
    void newDraftCarriesOnlySystemRequisitesAndListsWhatIsMissing() throws Exception {
        long id = flow.createDraft(VASIN);

        flow.list(VASIN)
                .andExpect(jsonPath("$", hasSize(7)))
                .andExpect(jsonPath(in(id, "docType")).value("PAYDOCBY"))
                .andExpect(jsonPath(in(id, "status.id")).value(17001))
                .andExpect(jsonPath(in(id, "status.name")).value("Черновик"))
                .andExpect(jsonPath(in(id, "status.businessDescription")).value(MISSING_REQUISITES))
                .andExpect(jsonPath(in(id, "status.iconName")).value("Warning"))
                .andExpect(jsonPath(in(id, "status.statusColor")).value("#8A8F98"))
                .andExpect(jsonPath(in(id, "attributes.length()")).value(3))
                .andExpect(jsonPath(requisite(id, "COMMON_COLUMNS_CUSTOMER_UNP")).value("791006979"))
                .andExpect(jsonPath(requisite(id, "COMMON_COLUMNS_DOC_DATE")).value("01.12.2026"))
                .andExpect(jsonPath(requisite(id, "COMMON_COLUMNS_CUSTOMER_CURRENCY_CODE")).value("933"))
                .andExpect(jsonPath(in(id, "customerCreatorId")).value(30700047))
                .andExpect(jsonPath(in(id, "postClientCreatorId")).value(2000000020))
                .andExpect(jsonPath(in(id, "serviceType")).value("INTERNET_CLIENT"))
                .andExpect(jsonPath(in(id, "isFavorite")).value(false));
    }

    @Test
    void datesDraftByBankLocalDateRatherThanUtc() throws Exception {
        clock.advance(java.time.Duration.ofHours(13));

        long id = flow.createDraft(VASIN);

        flow.list(VASIN).andExpect(jsonPath(requisite(id, "COMMON_COLUMNS_DOC_DATE")).value("02.12.2026"));
    }

    @Test
    void assignsIdsFollowingTheLastBankDocument() throws Exception {
        assertThat(flow.createDraft(VASIN)).isEqualTo(20095222L);
        assertThat(flow.createDraft(2000000021L)).isEqualTo(20095223L);
    }

    @Test
    void replaysResponseWhenSameRequestIsRepeatedWithSameIdempotencyKey() throws Exception {
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(asService(withJson(post(documents(VASIN)), NEW_DRAFT)).header(IDEMPOTENCY_KEY_HEADER, KEY))
                    .andExpect(status().isCreated())
                    .andExpect(header().string("Location", "/api/v1/clients/2000000020/documents/20095222"))
                    .andExpect(jsonPath("$.id").value(20095222));
        }

        flow.list(VASIN).andExpect(jsonPath("$", hasSize(7)));
    }

    @Test
    void rejectsReusedIdempotencyKeyWithDifferentBody() throws Exception {
        mvc.perform(asService(withJson(post(documents(VASIN)), NEW_DRAFT)).header(IDEMPOTENCY_KEY_HEADER, KEY))
                .andExpect(status().isCreated());

        mvc.perform(asService(withJson(post(documents(VASIN)), NEW_DRAFT.replace("INTERNET_CLIENT", "MOBILE_CLIENT")))
                        .header(IDEMPOTENCY_KEY_HEADER, KEY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Повторный запрос с тем же X-Idempotency-Key, но с отличными параметрами"));
    }

    @Test
    void rejectsReusedIdempotencyKeyForAnotherClient() throws Exception {
        mvc.perform(asService(withJson(post(documents(VASIN)), NEW_DRAFT)).header(IDEMPOTENCY_KEY_HEADER, KEY))
                .andExpect(status().isCreated());

        mvc.perform(asService(withJson(post(documents(2000000021L)), NEW_DRAFT)).header(IDEMPOTENCY_KEY_HEADER, KEY))
                .andExpect(status().isConflict());
    }

    @Test
    void doesNotRememberIdempotencyKeyOfFailedRequest() throws Exception {
        mvc.perform(asService(withJson(post(documents(VASIN)), NEW_DRAFT.replace("30700047", "1")))
                        .header(IDEMPOTENCY_KEY_HEADER, KEY))
                .andExpect(status().isNotFound());

        mvc.perform(asService(withJson(post(documents(VASIN)), NEW_DRAFT)).header(IDEMPOTENCY_KEY_HEADER, KEY))
                .andExpect(status().isCreated());
    }

    @Test
    void rejectsRequestWithoutIdempotencyKey() throws Exception {
        mvc.perform(asService(withJson(post(documents(VASIN)), NEW_DRAFT)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("Отсутствует или некорректен обязательный заголовок X-Idempotency-Key"));
    }

    @Test
    void rejectsIdempotencyKeyThatIsNotUuid() throws Exception {
        mvc.perform(asService(withJson(post(documents(VASIN)), NEW_DRAFT)).header(IDEMPOTENCY_KEY_HEADER, "retry-1"))
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"docType\": \"PAYDOCCUR\", \"serviceType\": \"INTERNET_CLIENT\", \"customerCreatorId\": 30700047}",
            "{\"docType\": \"PAYDOCBY\", \"serviceType\": \"BRANCH\", \"customerCreatorId\": 30700047}",
            "{\"serviceType\": \"INTERNET_CLIENT\", \"customerCreatorId\": 30700047}",
            "{\"docType\": \"PAYDOCBY\", \"customerCreatorId\": 30700047}",
            "{\"docType\": \"PAYDOCBY\", \"serviceType\": \"INTERNET_CLIENT\"}",
            "{\"docType\": \"PAYDOCBY\", "
    })
    void rejectsInvalidBody(String body) throws Exception {
        mvc.perform(idempotent(asService(withJson(post(documents(VASIN)), body))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        flow.list(VASIN).andExpect(jsonPath("$", hasSize(6)));
    }

    @Test
    void namesMissingFieldOfInvalidBody() throws Exception {
        mvc.perform(idempotent(asService(withJson(post(documents(VASIN)),
                        "{\"docType\": \"PAYDOCBY\", \"serviceType\": \"INTERNET_CLIENT\"}"))))
                .andExpect(jsonPath("$.message")
                        .value("Некорректное тело запроса: поле customerCreatorId обязательно"));
    }

    @Test
    void answersNotFoundForUnknownClient() throws Exception {
        mvc.perform(idempotent(asService(withJson(post(documents(2000000099L)), NEW_DRAFT))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Клиент с id=2000000099 не найден"));
    }

    @Test
    void answersNotFoundForUnknownCreator() throws Exception {
        mvc.perform(idempotent(asService(withJson(post(documents(VASIN)), NEW_DRAFT.replace("30700047", "1")))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Пользователь customerCreatorId=1 не найден"));
    }

    @Test
    void listReturnsTwentyDocumentsByDefault() throws Exception {
        long clientWithoutDocuments = 2000000023L;
        for (int i = 0; i < 21; i++) {
            flow.createDraft(clientWithoutDocuments);
        }

        mvc.perform(asService(get(documents(clientWithoutDocuments))))
                .andExpect(jsonPath("$", hasSize(20)));
    }
}
