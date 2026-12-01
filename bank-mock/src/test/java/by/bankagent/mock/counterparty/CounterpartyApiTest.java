package by.bankagent.mock.counterparty;

import static by.bankagent.mock.support.BankRequests.asService;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import by.bankagent.mock.support.BankMockTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

@BankMockTest
class CounterpartyApiTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void returnsCounterpartiesLinkedToClient() throws Exception {
        mvc.perform(asService(get("/api/v1/clients/2000000020/counterparties")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].counterparty_id", contains("CP-001", "CP-002", "CP-003")))
                .andExpect(jsonPath("$[1].name").value("ООО Бета"))
                .andExpect(jsonPath("$[1].unp").value("200000102"))
                .andExpect(jsonPath("$[1].account").value("BY02BPSB30121962750118273645"))
                .andExpect(jsonPath("$[1].bank").value("ОАО 'СБЕР БАНК' Г.МИНСК"))
                .andExpect(jsonPath("$[1].bic").value("BPSBBY2X"));
    }

    @Test
    void returnsEveryDirectoryRowWhenCounterpartyIdIsDuplicated() throws Exception {
        mvc.perform(asService(get("/api/v1/clients/2000000030/counterparties")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].counterparty_id",
                        contains("CP-007", "CP-007", "CP-009", "CP-010", "CP-010")))
                .andExpect(jsonPath("$[*].account", contains(
                        "BY96BPSB30121962750139390000", "BY47BPSB30121962750139400000",
                        "BY95BPSB30121962750139410000",
                        "BY46BPSB30121962750139420000", "BY94BPSB30121962750139430000")));
    }

    @Test
    void filtersByExactUnp() throws Exception {
        mvc.perform(asService(get("/api/v1/clients/2000000020/counterparties").param("unp", "200000102")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", contains("ООО Бета")));
    }

    @Test
    void doesNotMatchUnpByPrefix() throws Exception {
        mvc.perform(asService(get("/api/v1/clients/2000000020/counterparties").param("unp", "20000010")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", empty()));
    }

    @Test
    void filtersByNameFragmentIgnoringCase() throws Exception {
        mvc.perform(asService(get("/api/v1/clients/2000000030/counterparties").param("name", "астр")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", contains("ООО АСТРА", "ООО АСТРА")));
    }

    @Test
    void combinesUnpAndNameFilters() throws Exception {
        mvc.perform(asService(get("/api/v1/clients/2000000020/counterparties")
                        .param("unp", "200000102").param("name", "Альфа")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", empty()));
    }

    @Test
    void returnsEmptyArrayForClientWithoutCounterparties() throws Exception {
        mvc.perform(asService(get("/api/v1/clients/2000000023/counterparties")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", empty()));
    }

    @Test
    void answersNotFoundForUnknownClient() throws Exception {
        mvc.perform(asService(get("/api/v1/clients/2000000099/counterparties")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Клиент с id=2000000099 не найден"))
                .andExpect(jsonPath("$.path").value("/api/v1/clients/2000000099/counterparties"));
    }

    @Test
    void rejectsUnpWithCharactersOtherThanLettersAndDigits() throws Exception {
        mvc.perform(asService(get("/api/v1/clients/2000000020/counterparties").param("unp", "2000 0010")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Некорректное значение параметра unp: 2000 0010"));
    }
}
