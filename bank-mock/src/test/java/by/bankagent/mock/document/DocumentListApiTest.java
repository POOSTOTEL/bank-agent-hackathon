package by.bankagent.mock.document;

import static by.bankagent.mock.support.BankRequests.asClient;
import static by.bankagent.mock.support.BankRequests.asService;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import by.bankagent.mock.support.BankMockTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

@BankMockTest
class DocumentListApiTest {

    private static final String DOCUMENTS = "/api/v1/clients/2000000020/documents";

    @Autowired
    private MockMvc mvc;

    @Test
    void returnsDocumentsOfClientInCanonicalShape() throws Exception {
        mvc.perform(asService(get(DOCUMENTS)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id",
                        contains(20095192, 20095193, 20095194, 20095195, 20095196, 20095197)))
                .andExpect(jsonPath("$[0].docType").value("PAYDOCBY"))
                .andExpect(jsonPath("$[0].attributes", hasSize(19)))
                .andExpect(jsonPath("$[0].attributes[?(@.enumName=='PAYMENT_PURPOSE')].value")
                        .value("Оплата по договору № 12 от 02.11.2026 за товары"))
                .andExpect(jsonPath("$[0].attributes[?(@.enumName=='COMMON_COLUMNS_AMOUNT')].value")
                        .value("1250.00"))
                .andExpect(jsonPath("$[0].attributes[?(@.enumName=='COMMON_COLUMNS_DATE_EXECUTION')].value")
                        .value("11.11.2026 10:17:45"))
                .andExpect(jsonPath("$[0].status.id").value(17041))
                .andExpect(jsonPath("$[0].status.name").value("Исполнен"))
                .andExpect(jsonPath("$[0].status.businessDescription").value(nullValue()))
                .andExpect(jsonPath("$[0].status.iconName").value("Success"))
                .andExpect(jsonPath("$[0].status.statusColor").value("#21A19A"))
                .andExpect(jsonPath("$[0].customerCreatorId").value(30700047))
                .andExpect(jsonPath("$[0].postClientCreatorId").value(2000000020L))
                .andExpect(jsonPath("$[0].serviceType").value("MOBILE_CLIENT"))
                .andExpect(jsonPath("$[0].isFavorite").value(false))
                .andExpect(jsonPath("$[1].isFavorite").value(true));
    }

    @Test
    void filtersByDocumentDateRangeIncludingBothBounds() throws Exception {
        mvc.perform(asService(get(DOCUMENTS).param("dateFrom", "2026-11-13").param("dateTo", "2026-11-17")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", contains(20095194, 20095195, 20095196)));
    }

    @Test
    void filtersByLowerDateBoundOnly() throws Exception {
        mvc.perform(asService(get(DOCUMENTS).param("dateFrom", "2026-11-18")))
                .andExpect(jsonPath("$[*].id", contains(20095197)));
    }

    @Test
    void filtersByUpperDateBoundOnly() throws Exception {
        mvc.perform(asService(get(DOCUMENTS).param("dateTo", "2026-11-11")))
                .andExpect(jsonPath("$[*].id", contains(20095192)));
    }

    @Test
    void filtersFavoriteDocuments() throws Exception {
        mvc.perform(asService(get(DOCUMENTS).param("isFavorite", "true")))
                .andExpect(jsonPath("$[*].id", contains(20095193, 20095196)));
    }

    @Test
    void filtersNonFavoriteDocuments() throws Exception {
        mvc.perform(asService(get(DOCUMENTS).param("isFavorite", "false")))
                .andExpect(jsonPath("$[*].id", contains(20095192, 20095194, 20095195, 20095197)));
    }

    @Test
    void filtersByStatusId() throws Exception {
        mvc.perform(asService(get(DOCUMENTS).param("statusId", "17041")))
                .andExpect(jsonPath("$", hasSize(6)));
        mvc.perform(asService(get(DOCUMENTS).param("statusId", "17020")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", empty()));
    }

    @Test
    void filtersByDocType() throws Exception {
        mvc.perform(asService(get(DOCUMENTS).param("docType", "PAYDOCBY")))
                .andExpect(jsonPath("$", hasSize(6)));
        mvc.perform(asService(get(DOCUMENTS).param("docType", "PAYDOCCUR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", empty()));
    }

    @Test
    void appliesLimitAndOffsetAfterFiltering() throws Exception {
        mvc.perform(asService(get(DOCUMENTS).param("isFavorite", "false").param("limit", "2").param("offset", "1")))
                .andExpect(jsonPath("$[*].id", contains(20095194, 20095195)));
    }

    @Test
    void returnsEmptyPageWhenOffsetExceedsTotal() throws Exception {
        mvc.perform(asService(get(DOCUMENTS).param("offset", "6")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", empty()));
    }

    @Test
    void acceptsBoundaryPagingValues() throws Exception {
        mvc.perform(asService(get(DOCUMENTS).param("limit", "1").param("offset", "0")))
                .andExpect(jsonPath("$[*].id", contains(20095192)));
        mvc.perform(asService(get(DOCUMENTS).param("limit", "100")))
                .andExpect(jsonPath("$", hasSize(6)));
    }

    @ParameterizedTest
    @CsvSource({
            "limit,     0,          Параметр limit должен быть в диапазоне от 1 до 100",
            "limit,     101,        Параметр limit должен быть в диапазоне от 1 до 100",
            "offset,    -1,         Параметр offset не может быть отрицательным",
            "dateFrom,  13.11.2026, Некорректное значение параметра dateFrom: 13.11.2026",
            "dateTo,    2026-13-01, Некорректное значение параметра dateTo: 2026-13-01",
            "statusId,  done,       Некорректное значение параметра statusId: done",
            "limit,     ten,        Некорректное значение параметра limit: ten"
    })
    void rejectsInvalidQueryParameter(String name, String value, String message) throws Exception {
        mvc.perform(asService(get(DOCUMENTS).param(name, value)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(message));
    }

    @Test
    void rejectsDateRangeWithStartAfterEnd() throws Exception {
        mvc.perform(asService(get(DOCUMENTS).param("dateFrom", "2026-11-18").param("dateTo", "2026-11-17")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Параметр dateFrom не может быть позже dateTo"));
    }

    @Test
    void acceptsDateRangeOfSingleDay() throws Exception {
        mvc.perform(asService(get(DOCUMENTS).param("dateFrom", "2026-11-17").param("dateTo", "2026-11-17")))
                .andExpect(jsonPath("$[*].id", contains(20095196)));
    }

    @Test
    void returnsEmptyArrayForClientWithoutDocuments() throws Exception {
        mvc.perform(asService(get("/api/v1/clients/2000000023/documents")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", empty()));
    }

    @Test
    void answersNotFoundForUnknownClient() throws Exception {
        mvc.perform(asService(get("/api/v1/clients/2000000099/documents")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Клиент с id=2000000099 не найден"));
    }

    @Test
    void forbidsReadingDocumentsOfAnotherClient() throws Exception {
        mvc.perform(asClient(2000000021L, get(DOCUMENTS)))
                .andExpect(status().isForbidden());
    }
}
