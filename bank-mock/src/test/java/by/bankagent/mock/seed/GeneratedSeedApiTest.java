package by.bankagent.mock.seed;

import static by.bankagent.mock.support.BankRequests.asClient;
import static by.bankagent.mock.support.BankRequests.asService;
import static by.bankagent.mock.support.PaymentFlow.requisites;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import by.bankagent.mock.MockState;
import by.bankagent.mock.client.ClientProfile;
import by.bankagent.mock.support.PaymentFlow;
import by.bankagent.mock.support.TestClockConfiguration;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The mock started with its default seed location serves the generated data set.
 * The checksum of account numbers is verified here, although it is off by default: the generated set must pass it.
 */
@SpringBootTest(properties = {
        "bank-mock.execution.scheduling-enabled=false",
        "bank-mock.iban.verify-checksum=true"
})
@AutoConfigureMockMvc
@Import(TestClockConfiguration.class)
class GeneratedSeedApiTest {

    private static final long VASIN = 2000000020L;
    private static final long BELY = 2000000022L;
    private static final long KHMURY = 2000000023L;
    private static final long NEFTEKHIM = 2000000030L;
    private static final long POZHSNAB = 2000000033L;
    private static final long TRICOLOR = 2000000040L;
    private static final long SEWING_WORKSHOP = 2000000050L;
    private static final String DOCUMENTS = "/api/v1/clients/{id}/documents";
    private static final String COUNTERPARTIES = "/api/v1/clients/{id}/counterparties";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private MockState mockState;
    @Autowired
    private SeedData seed;

    @BeforeEach
    void restoreSeedData() {
        mockState.reset();
    }

    @Test
    void everyAccountOfEveryClientHasBalanceAndValidChecksum() throws Exception {
        for (ClientProfile client : seed.clients()) {
            for (String account : client.accounts()) {
                mvc.perform(asClient(client.id(), get("/api/v1/accounts/{account}/balance", account)))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.clientId").value(client.id()));
            }
        }
    }

    @Test
    void accountBelongsToOneClientOnly() throws Exception {
        mvc.perform(asClient(2000000030L, get("/api/v1/accounts/BY23BPSB30121962750139330010/balance")))
                .andExpect(status().isForbidden());
        mvc.perform(asClient(VASIN, get("/api/v1/accounts/BY23BPSB30121962750139330010/balance")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value("24950.00"));
    }

    @Test
    void counterpartyWithTwoAccountsIsTwoRecordsWithDifferentIdentifiers() throws Exception {
        mvc.perform(asService(get(COUNTERPARTIES, NEFTEKHIM).param("unp", "200000107")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].counterparty_id", contains("CP-007", "CP-016")))
                .andExpect(jsonPath("$[*].name", everyItem(is("ООО АСТРА"))))
                .andExpect(jsonPath("$[*].account",
                        contains("BY96BPSB30121962750139390000", "BY47BPSB30121962750139400000")));
        mvc.perform(asService(get(COUNTERPARTIES, NEFTEKHIM).param("name", "омикрон")))
                .andExpect(jsonPath("$[*].counterparty_id", contains("CP-010", "CP-017")));
    }

    @Test
    void clientWithAccountsInTwoBanksIsFabricSupplierInDirectoriesOfOtherClients() throws Exception {
        String profile = mvc.perform(asService(get("/api/v1/clients/{id}", TRICOLOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("ООО Триколор"))
                .andExpect(jsonPath("$.branch.bic").value("ALBEBY2X"))
                .andReturn().getResponse().getContentAsString();
        List<String> accounts = JsonPath.read(profile, "$.accounts");
        String tricolorUnp = JsonPath.read(profile, "$.unp");

        mvc.perform(asService(get(COUNTERPARTIES, SEWING_WORKSHOP).param("unp", tricolorUnp)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", everyItem(is("ООО Триколор"))))
                .andExpect(jsonPath("$[*].bic", contains("ALBEBY2X", "GAOMBY2X")))
                .andExpect(jsonPath("$[*].account", contains(accounts.toArray())));
        mvc.perform(asClient(TRICOLOR, get("/api/v1/accounts/{account}/balance", accounts.get(1))))
                .andExpect(status().isOk());
    }

    @Test
    void recipientKnownOnlyFromHistoryIsPaidButAbsentFromDirectory() throws Exception {
        mvc.perform(asService(get(COUNTERPARTIES, NEFTEKHIM).param("unp", "200000108")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", empty()));
        mvc.perform(asService(get(DOCUMENTS, NEFTEKHIM).param("limit", "100")))
                .andExpect(jsonPath("$[*].attributes[?(@.enumName=='COMMON_COLUMNS_CONTRAGENT')].value",
                        hasItem("ООО Тета")));
    }

    @Test
    void activeClientHasDocumentsInEveryStatusOfTheSet() throws Exception {
        mvc.perform(asService(get(DOCUMENTS, VASIN).param("statusId", "17041").param("limit", "100")))
                .andExpect(jsonPath("$", hasSize(greaterThan(20))));
        mvc.perform(asService(get(DOCUMENTS, VASIN).param("statusId", "17020")))
                .andExpect(jsonPath("$[*].attributes[?(@.enumName=='COMMON_COLUMNS_AMOUNT')].value",
                        contains("1950.00")));
        mvc.perform(asService(get(DOCUMENTS, VASIN).param("statusId", "17001")))
                .andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(asService(get(DOCUMENTS, BELY).param("statusId", "17050")))
                .andExpect(jsonPath("$[*].status.businessDescription",
                        contains("Недостаточно средств на счете BY66BPSB30121962750139330012")));
    }

    @Test
    void activeClientKeepsTemplatesInFavourites() throws Exception {
        mvc.perform(asService(get(DOCUMENTS, VASIN).param("isFavorite", "true")))
                .andExpect(jsonPath("$[*].attributes[?(@.enumName=='COMMON_COLUMNS_CONTRAGENT')].value",
                        containsInAnyOrder("ООО Альфа", "ООО Бизнес-центр Меридиан", "ООО Телеком Сфера")));
    }

    @Test
    void edgeClientsHaveNoDocumentsOrNoDirectory() throws Exception {
        mvc.perform(asService(get(DOCUMENTS, KHMURY))).andExpect(status().isOk()).andExpect(jsonPath("$", empty()));
        mvc.perform(asService(get(COUNTERPARTIES, KHMURY)))
                .andExpect(jsonPath("$[*].name", contains("ООО Вектор", "ООО Вектор Плюс")));
        mvc.perform(asService(get(COUNTERPARTIES, POZHSNAB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", empty()));
        mvc.perform(asService(get("/api/v1/clients/2000000024")))
                .andExpect(jsonPath("$.accounts", empty()))
                .andExpect(jsonPath("$.type.id").value(2));
        mvc.perform(asService(get("/api/v1/clients/2000000034")))
                .andExpect(jsonPath("$.accounts", empty()))
                .andExpect(jsonPath("$.branch.bic").value("BPSBBY2X"));
    }

    @Test
    void draftFromTheSetBecomesReadyToSignOnceMissingRequisitesAreFilled() throws Exception {
        PaymentFlow flow = new PaymentFlow(mvc);
        String drafts = mvc.perform(asService(get(DOCUMENTS, VASIN).param("statusId", "17001")))
                .andReturn().getResponse().getContentAsString();
        long draftId = ((Number) JsonPath.read(drafts, "$[0].id")).longValue();

        flow.fill(VASIN, draftId, requisites("PAYMENT_TYPE", "1", "PAYMENT_URGENCY", "21", "CHARGES_TYPE", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status.id").value(17001))
                .andExpect(jsonPath("$.status.businessDescription").value("Не заполнены обязательные реквизиты: "
                        + "PAYMENT_PURPOSE, COMMON_COLUMNS_DOC_NUMBER, COMMON_COLUMNS_AMOUNT"));
        flow.fill(VASIN, draftId, requisites("PAYMENT_PURPOSE", "Оплата по счету № 5 за материалы",
                        "COMMON_COLUMNS_DOC_NUMBER", "2026900", "COMMON_COLUMNS_AMOUNT", "100.00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status.id").value(17010))
                .andExpect(jsonPath("$.attributes[?(@.enumName=='COMMON_COLUMNS_CONTRAGENT_ACCOUNT')].value")
                        .value("BY98BPSB30121962750139350000"));
    }

    @Test
    void requisitesOfDirectoryRecordPassStrictValidationOfNewPayment() throws Exception {
        PaymentFlow flow = new PaymentFlow(mvc);
        long draftId = flow.createDraft(VASIN);

        flow.fill(VASIN, draftId, requisites(
                        "COMMON_COLUMNS_CUSTOMER_ACCOUNT", "BY54BPSB30121692710539330020",
                        "COMMON_COLUMNS_CONTRAGENT_ACCOUNT", "BY28BPSB30121962750118273645"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.attributes[?(@.enumName=='COMMON_COLUMNS_CUSTOMER_ACCOUNT')].value")
                        .value("BY54BPSB30121692710539330020"))
                .andExpect(jsonPath("$.attributes[?(@.enumName=='COMMON_COLUMNS_CONTRAGENT_ACCOUNT')].value")
                        .value("BY28BPSB30121962750118273645"));
        flow.fill(VASIN, draftId, requisites("COMMON_COLUMNS_CONTRAGENT_ACCOUNT", "BY02BPSB30121962750118273645"))
                .andExpect(status().isUnprocessableEntity());
    }
}
