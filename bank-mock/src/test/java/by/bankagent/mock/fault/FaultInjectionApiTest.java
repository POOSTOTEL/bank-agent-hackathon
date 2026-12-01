package by.bankagent.mock.fault;

import static by.bankagent.mock.support.BankRequests.REQUEST_ID;
import static by.bankagent.mock.support.BankRequests.REQUEST_ID_HEADER;
import static by.bankagent.mock.support.BankRequests.asService;
import static by.bankagent.mock.support.BankRequests.idempotent;
import static by.bankagent.mock.support.BankRequests.withJson;
import static by.bankagent.mock.support.PaymentFlow.NEW_DRAFT;
import static by.bankagent.mock.support.PaymentFlow.VASIN;
import static by.bankagent.mock.support.PaymentFlow.documents;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;

import by.bankagent.mock.MockState;
import by.bankagent.mock.support.BankMockTest;
import by.bankagent.mock.support.MutableClock;
import by.bankagent.mock.support.RecordingPause;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@BankMockTest
class FaultInjectionApiTest {

    private static final String BALANCE = "/api/v1/accounts/BY65BPSB30121926726139330221/balance";

    @Autowired
    private MockMvc mvc;
    @Autowired
    private MockState mockState;
    @Autowired
    private MutableClock clock;
    @Autowired
    private RecordingPause pause;

    @BeforeEach
    void startWithoutFaults() {
        mockState.reset();
        clock.reset();
        pause.reset();
    }

    @Test
    void returnsInjectedServerErrorInStandardFormat() throws Exception {
        inject("DOCUMENT_LIST", "{\"status\": 500}").andExpect(status().isOk());

        listDocuments()
                .andExpect(status().isInternalServerError())
                .andExpect(header().string(REQUEST_ID_HEADER, REQUEST_ID))
                .andExpect(jsonPath("$.timestamp").value("2026-12-01T09:00:00Z"))
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.error").value("Internal Server Error"))
                .andExpect(jsonPath("$.message").value("Внутренняя ошибка сервиса ДБО"))
                .andExpect(jsonPath("$.path").value("/api/v1/clients/2000000020/documents"));
    }

    @Test
    void failsOnlyTheOperationTheFaultWasInjectedFor() throws Exception {
        inject("DOCUMENT_LIST", "{\"status\": 500}");

        mvc.perform(asService(get("/api/v1/clients/2000000020"))).andExpect(status().isOk());
        mvc.perform(asService(get("/api/v1/clients/2000000020/counterparties"))).andExpect(status().isOk());
    }

    @Test
    void stopsFailingAfterConfiguredNumberOfCalls() throws Exception {
        inject("DOCUMENT_LIST", "{\"status\": 500, \"times\": 2}");

        listDocuments().andExpect(status().isInternalServerError());
        listDocuments().andExpect(status().isInternalServerError());
        listDocuments().andExpect(status().isOk());
    }

    @Test
    void keepsFailingUntilRemovedWhenNumberOfCallsIsNotGiven() throws Exception {
        inject("DOCUMENT_LIST", "{\"status\": 500}");
        for (int call = 0; call < 3; call++) {
            listDocuments().andExpect(status().isInternalServerError());
        }

        mvc.perform(delete("/mock/faults/DOCUMENT_LIST")).andExpect(status().isNoContent());

        listDocuments().andExpect(status().isOk());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "502 | ABS_UNAVAILABLE | АБС недоступна или вернула некорректный ответ",
            "504 | ABS_TIMEOUT | Превышено время ожидания ответа от АБС",
            "500 | INTERNAL_ERROR | Внутренняя ошибка сервиса ДБО",
            "503 | SERVICE_UNAVAILABLE | Имитация сбоя банка: HTTP 503"
    })
    void returnsInjectedBalanceErrorInCodedFormat(int status, String code, String message) throws Exception {
        inject("ACCOUNT_BALANCE", "{\"status\": " + status + "}");

        mvc.perform(asService(get(BALANCE)))
                .andExpect(status().is(status))
                .andExpect(jsonPath("$.requestId").value(REQUEST_ID))
                .andExpect(jsonPath("$.error.code").value(code))
                .andExpect(jsonPath("$.error.message").value(message));
    }

    @Test
    void delaysResponseWithoutFailingWhenOnlyDelayIsGiven() throws Exception {
        inject("ACCOUNT_BALANCE", "{\"delayMs\": 1500}").andExpect(status().isOk());

        mvc.perform(asService(get(BALANCE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value("11040.00"));

        assertThat(pause.pauses()).containsExactly(Duration.ofMillis(1500));
    }

    @Test
    void delaysAndThenFailsWhenBothAreGiven() throws Exception {
        inject("ACCOUNT_BALANCE", "{\"status\": 504, \"delayMs\": 3000}");

        mvc.perform(asService(get(BALANCE))).andExpect(status().isGatewayTimeout());

        assertThat(pause.pauses()).containsExactly(Duration.ofSeconds(3));
    }

    @Test
    void doesNotPauseWhenFaultHasNoDelayOrNoFaultIsSet() throws Exception {
        mvc.perform(asService(get(BALANCE))).andExpect(status().isOk());
        inject("ACCOUNT_BALANCE", "{\"status\": 500}");
        mvc.perform(asService(get(BALANCE))).andExpect(status().isInternalServerError());

        assertThat(pause.pauses()).isEmpty();
    }

    @Test
    void checksRequestContractBeforeApplyingFault() throws Exception {
        inject("CLIENT_PROFILE", "{\"status\": 500, \"times\": 1}");

        mvc.perform(get("/api/v1/clients/2000000020").header(REQUEST_ID_HEADER, REQUEST_ID))
                .andExpect(status().isUnauthorized());
        mvc.perform(asService(get("/api/v1/clients/2000000020")))
                .andExpect(status().isInternalServerError());
    }

    @Test
    void failedWriteOperationChangesNothing() throws Exception {
        inject("DOCUMENT_CREATE", "{\"status\": 500, \"times\": 1}");

        mvc.perform(idempotent(asService(withJson(post(documents(VASIN)), NEW_DRAFT))))
                .andExpect(status().isInternalServerError());

        listDocuments().andExpect(jsonPath("$", hasSize(6)));
    }

    @Test
    void listsActiveFaultsWithRemainingCalls() throws Exception {
        inject("DOCUMENT_LIST", "{\"status\": 500, \"times\": 3, \"delayMs\": 200}");
        inject("ACCOUNT_BALANCE", "{\"status\": 502}");
        listDocuments();

        mvc.perform(get("/mock/faults"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].operation", contains("ACCOUNT_BALANCE", "DOCUMENT_LIST")))
                .andExpect(jsonPath("$[0].status").value(502))
                .andExpect(jsonPath("$[0].remainingCalls").value(nullValue()))
                .andExpect(jsonPath("$[0].delayMs").value(0))
                .andExpect(jsonPath("$[1].status").value(500))
                .andExpect(jsonPath("$[1].remainingCalls").value(2))
                .andExpect(jsonPath("$[1].delayMs").value(200));
    }

    @Test
    void replacesFaultOfSameOperation() throws Exception {
        inject("DOCUMENT_LIST", "{\"status\": 500}");
        inject("DOCUMENT_LIST", "{\"status\": 503}")
                .andExpect(jsonPath("$.operation").value("DOCUMENT_LIST"))
                .andExpect(jsonPath("$.status").value(503));

        listDocuments().andExpect(status().isServiceUnavailable());
        mvc.perform(get("/mock/faults")).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void removesAllFaultsAtOnce() throws Exception {
        inject("DOCUMENT_LIST", "{\"status\": 500}");
        inject("ACCOUNT_BALANCE", "{\"status\": 502}");

        mvc.perform(delete("/mock/faults")).andExpect(status().isNoContent());

        mvc.perform(get("/mock/faults")).andExpect(jsonPath("$", empty()));
        listDocuments().andExpect(status().isOk());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "DOCUMENT_LIST | {\"status\": 200} | Поле status должно быть известным кодом ошибки HTTP от 400 до 599",
            "DOCUMENT_LIST | {\"status\": 399} | Поле status должно быть известным кодом ошибки HTTP от 400 до 599",
            "DOCUMENT_LIST | {\"status\": 600} | Поле status должно быть известным кодом ошибки HTTP от 400 до 599",
            "DOCUMENT_LIST | {\"status\": 599} | Поле status должно быть известным кодом ошибки HTTP от 400 до 599",
            "DOCUMENT_LIST | {\"status\": 500, \"times\": 0} | Поле times должно быть положительным",
            "DOCUMENT_LIST | {\"status\": 500, \"delayMs\": -1} | Поле delayMs не может быть отрицательным",
            "DOCUMENT_LIST | {} | Укажите status и/или delayMs",
            "DOCUMENT_LIST | {\"delayMs\": 0} | Укажите status и/или delayMs",
            "TRANSFER_MONEY | {\"status\": 500} | Некорректное значение параметра operation: TRANSFER_MONEY"
    })
    void rejectsInvalidFaultDefinition(String operation, String body, String message) throws Exception {
        inject(operation, body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(message));

        mvc.perform(get("/mock/faults")).andExpect(jsonPath("$", empty()));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "{\"status\": 400}",
            "{\"status\": 511}",
            "{\"status\": 500, \"times\": 1}",
            "{\"delayMs\": 1}"
    })
    void acceptsBoundaryFaultDefinition(String body) throws Exception {
        inject("DOCUMENT_LIST", body).andExpect(status().isOk());
    }

    @Test
    void resetRestoresSeedDataAndRemovesFaults() throws Exception {
        mvc.perform(idempotent(asService(withJson(post(documents(VASIN)), NEW_DRAFT))))
                .andExpect(status().isCreated());
        inject("ACCOUNT_BALANCE", "{\"status\": 502}");

        mvc.perform(post("/mock/reset")).andExpect(status().isNoContent());

        listDocuments().andExpect(jsonPath("$", hasSize(6)));
        mvc.perform(asService(get(BALANCE))).andExpect(status().isOk());
        mvc.perform(get("/mock/faults")).andExpect(jsonPath("$", empty()));
    }

    @Test
    void adminMethodsDoNotRequireBankHeaders() throws Exception {
        mvc.perform(get("/mock/faults")).andExpect(status().isOk());
        mvc.perform(get("/mock/faults").header(HttpHeaders.AUTHORIZATION, "Basic x")).andExpect(status().isOk());
    }

    private ResultActions inject(String operation, String body) throws Exception {
        return mvc.perform(withJson(put("/mock/faults/" + operation), body));
    }

    private ResultActions listDocuments() throws Exception {
        return mvc.perform(asService(get(documents(VASIN))));
    }
}
