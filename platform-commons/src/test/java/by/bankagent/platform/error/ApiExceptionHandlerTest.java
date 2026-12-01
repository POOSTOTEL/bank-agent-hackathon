package by.bankagent.platform.error;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import by.bankagent.platform.support.ProbeController;
import by.bankagent.platform.support.TestApplication;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(classes = TestApplication.class)
@AutoConfigureMockMvc
class ApiExceptionHandlerTest {

    private static final String BANK_UNAVAILABLE_RU = "Банк временно недоступен. Попробуйте повторить запрос через минуту.";
    private static final String BANK_UNAVAILABLE_EN = "The bank is temporarily unavailable. Please try again in a minute.";
    private static final String TRACE_ID_PATTERN = "[0-9a-f]{32}";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void answersWithProblemDetailInRussianByDefault() throws Exception {
        mockMvc.perform(get("/probe/failures/common"))
                .andExpect(status().isBadGateway())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(502))
                .andExpect(jsonPath("$.code").value("BANK_UNAVAILABLE"))
                .andExpect(jsonPath("$.retryable").value(true))
                .andExpect(jsonPath("$.detail").value(BANK_UNAVAILABLE_RU))
                .andExpect(jsonPath("$.instance").value("/probe/failures/common"))
                .andExpect(jsonPath("$.traceId").value(matchesPattern(TRACE_ID_PATTERN)));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "en               | " + BANK_UNAVAILABLE_EN,
            "en-US,en;q=0.9   | " + BANK_UNAVAILABLE_EN,
            "ru-BY            | " + BANK_UNAVAILABLE_RU,
            "de               | " + BANK_UNAVAILABLE_RU,
            "de,en;q=0.5      | " + BANK_UNAVAILABLE_EN})
    void choosesTheLanguageByAcceptLanguage(String acceptLanguage, String expectedDetail) throws Exception {
        mockMvc.perform(get("/probe/failures/common").header(HttpHeaders.ACCEPT_LANGUAGE, acceptLanguage))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("BANK_UNAVAILABLE"))
                .andExpect(jsonPath("$.detail").value(expectedDetail));
    }

    @Test
    void takesTheTextOfAServiceCodeFromTheServiceBundleWithArguments() throws Exception {
        mockMvc.perform(get("/probe/failures/service"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PROBE_LIMIT_EXCEEDED"))
                .andExpect(jsonPath("$.retryable").value(false))
                .andExpect(jsonPath("$.detail").value("Превышен лимит попыток: 3."));

        mockMvc.perform(get("/probe/failures/service").header(HttpHeaders.ACCEPT_LANGUAGE, "en"))
                .andExpect(jsonPath("$.detail").value("The attempt limit is exceeded: 3."));
    }

    @Test
    void addsExtensionMembersOfTheException() throws Exception {
        mockMvc.perform(get("/probe/failures/extension"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("REQUISITE_INVALID"))
                .andExpect(jsonPath("$.missingRequisites[0]").value("PAYMENT_PURPOSE"))
                .andExpect(jsonPath("$.missingRequisites[1]").value("COMMON_COLUMNS_AMOUNT"));
    }

    @Test
    void passesOnAnErrorOfAnotherServiceUnchanged() throws Exception {
        mockMvc.perform(get("/probe/failures/remote").header(HttpHeaders.ACCEPT_LANGUAGE, "en"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INTENT_EXPIRED"))
                .andExpect(jsonPath("$.retryable").value(false))
                .andExpect(jsonPath("$.detail").value(ProbeController.REMOTE_DETAIL))
                .andExpect(jsonPath("$.attemptsLeft").value(2));
    }

    @Test
    void explainsACodeWithoutTextInsteadOfShowingItBare() throws Exception {
        mockMvc.perform(get("/probe/failures/untranslated"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("PROBE_UNTRANSLATED"))
                .andExpect(jsonPath("$.retryable").value(true))
                .andExpect(jsonPath("$.detail")
                        .value("Произошла ошибка (код PROBE_UNTRANSLATED). Попробуйте повторить запрос позже."));
    }

    @Test
    void hidesTheDetailsOfAnUnexpectedFailure() throws Exception {
        String body = mockMvc.perform(get("/probe/failures/unexpected").header(HttpHeaders.ACCEPT_LANGUAGE, "en"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.retryable").value(false))
                .andExpect(jsonPath("$.detail")
                        .value("Internal service error. We already know about it; please try again later."))
                .andReturn().getResponse().getContentAsString();

        assertThat(body)
                .doesNotContain(ProbeController.INTERNAL_MESSAGE)
                .doesNotContain("IllegalStateException")
                .doesNotContain("by.bankagent");
    }

    @Test
    void listsTheInvalidFieldsOfARequestBody() throws Exception {
        mockMvc.perform(post("/probe/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": " ", "count": 0}"""))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.detail")
                        .value("Некоторые поля запроса заполнены неверно. Исправьте их и повторите."))
                .andExpect(jsonPath("$.violations.length()").value(2))
                .andExpect(jsonPath("$.violations[?(@.field == 'name')].message").isNotEmpty())
                .andExpect(jsonPath("$.violations[?(@.field == 'count')].message").isNotEmpty());
    }

    @Test
    void reportsAnInvalidRequestParameter() throws Exception {
        mockMvc.perform(get("/probe/orders").param("limit", "101"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.violations.length()").value(1))
                .andExpect(jsonPath("$.violations[0].field").value("limit"));
    }

    @Test
    void reportsAViolationRaisedByAValidatedBean() throws Exception {
        mockMvc.perform(get("/probe/pages").param("limit", "0"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.violations.length()").value(1))
                .andExpect(jsonPath("$.violations[0].field").value("pageSize.limit"));
    }

    @Test
    void answersAMalformedBodyWithALocalizedProblem() throws Exception {
        mockMvc.perform(post("/probe/orders").contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"))
                .andExpect(jsonPath("$.detail")
                        .value("Запрос составлен некорректно. Проверьте формат данных и повторите."));
    }

    @Test
    void answersAnUnknownAddressWithNotFound() throws Exception {
        mockMvc.perform(get("/probe/nowhere").header(HttpHeaders.ACCEPT_LANGUAGE, "en"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.detail").value("The requested object was not found."));
    }

    @Test
    void answersAnUnsupportedMethodWithMethodNotAllowed() throws Exception {
        mockMvc.perform(post("/probe/context"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"))
                .andExpect(jsonPath("$.retryable").value(false));
    }
}
