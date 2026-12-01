package by.bankagent.facade;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import by.bankagent.facade.support.FacadeIntegrationTest;
import org.junit.jupiter.api.Test;

class ChatFacadeApplicationTest extends FacadeIntegrationTest {

    @Test
    void startsAndReportsHealthUp() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }
}
