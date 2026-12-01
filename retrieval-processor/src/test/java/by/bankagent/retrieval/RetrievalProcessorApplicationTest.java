package by.bankagent.retrieval;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import by.bankagent.retrieval.support.IntegrationTest;
import org.junit.jupiter.api.Test;

class RetrievalProcessorApplicationTest extends IntegrationTest {

    @Test
    void startsAndReportsHealthUp() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }
}
