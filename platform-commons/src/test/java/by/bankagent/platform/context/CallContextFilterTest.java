package by.bankagent.platform.context;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import by.bankagent.contracts.common.HeaderNames;
import by.bankagent.platform.support.TestApplication;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(classes = TestApplication.class)
@AutoConfigureMockMvc
class CallContextFilterTest {

    private static final String REQUEST_ID = "5f0c1d2e-8a4b-4c6d-9e7f-0a1b2c3d4e5f";
    private static final String UUID_PATTERN = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";
    private static final String TRACE_ID = "4bf92f3577b34da6a3ce929d0e0e4736";
    private static final String TRACEPARENT = "00-" + TRACE_ID + "-00f067aa0ba902b7-01";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void fillsMdcFromTheCrossCuttingHeaders() throws Exception {
        mockMvc.perform(get("/probe/context")
                        .header(HeaderNames.REQUEST_ID, REQUEST_ID)
                        .header(HeaderNames.CLIENT_ID, "2000000020")
                        .header(HeaderNames.USER_ID, "30700047")
                        .header(HeaderNames.CHAT_ID, "chat-17")
                        .header(HeaderNames.TURN_ID, "turn-3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requestId").value(REQUEST_ID))
                .andExpect(jsonPath("$.clientId").value("2000000020"))
                .andExpect(jsonPath("$.userId").value("30700047"))
                .andExpect(jsonPath("$.chatId").value("chat-17"))
                .andExpect(jsonPath("$.turnId").value("turn-3"));
    }

    @Test
    void putsTheTraceOfTheRequestIntoMdc() throws Exception {
        mockMvc.perform(get("/probe/context").header(HeaderNames.TRACEPARENT, TRACEPARENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.traceId").value(TRACE_ID))
                .andExpect(jsonPath("$.spanId").value(matchesPattern("[0-9a-f]{16}")));
    }

    @Test
    void startsATraceWhenTheCallerSentNone() throws Exception {
        mockMvc.perform(get("/probe/context"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.traceId").value(matchesPattern("[0-9a-f]{32}")));
    }

    @Test
    void returnsTheRequestIdToTheCaller() throws Exception {
        mockMvc.perform(get("/probe/context").header(HeaderNames.REQUEST_ID, REQUEST_ID))
                .andExpect(header().string(HeaderNames.REQUEST_ID, REQUEST_ID));
    }

    @Test
    void createsARequestIdWhenTheHeaderIsMissing() throws Exception {
        MvcResult result = mockMvc.perform(get("/probe/context"))
                .andExpect(jsonPath("$.requestId").value(matchesPattern(UUID_PATTERN)))
                .andReturn();

        String created = result.getResponse().getHeader(HeaderNames.REQUEST_ID);
        assertThat(created).matches(UUID_PATTERN);
        assertThat(result.getResponse().getContentAsString()).contains("\"requestId\":\"" + created + "\"");
    }

    @Test
    void replacesARequestIdThatIsNotAUuid() throws Exception {
        mockMvc.perform(get("/probe/context").header(HeaderNames.REQUEST_ID, "order-42"))
                .andExpect(header().string(HeaderNames.REQUEST_ID, matchesPattern(UUID_PATTERN)))
                .andExpect(jsonPath("$.requestId").value(matchesPattern(UUID_PATTERN)));
    }

    @Test
    void ignoresIdentifiersOfAnUnexpectedShape() throws Exception {
        mockMvc.perform(get("/probe/context")
                        .header(HeaderNames.CLIENT_ID, "2000000020 OR 1=1")
                        .header(HeaderNames.USER_ID, "admin")
                        .header(HeaderNames.CHAT_ID, "chat 17\tinjected")
                        .header(HeaderNames.TURN_ID, "t".repeat(65)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clientId").doesNotExist())
                .andExpect(jsonPath("$.userId").doesNotExist())
                .andExpect(jsonPath("$.chatId").doesNotExist())
                .andExpect(jsonPath("$.turnId").doesNotExist());
    }

    @Test
    void clearsTheContextAfterTheRequest() throws Exception {
        mockMvc.perform(get("/probe/context")
                        .header(HeaderNames.REQUEST_ID, REQUEST_ID)
                        .header(HeaderNames.CLIENT_ID, "2000000020")
                        .header(HeaderNames.USER_ID, "30700047")
                        .header(HeaderNames.CHAT_ID, "chat-17")
                        .header(HeaderNames.TURN_ID, "turn-3"))
                .andExpect(status().isOk());

        assertThat(MDC.get(CallContext.REQUEST_ID)).isNull();
        assertThat(CallContext.clientId()).isEmpty();
        assertThat(CallContext.userId()).isEmpty();
        assertThat(CallContext.chatId()).isEmpty();
        assertThat(CallContext.turnId()).isEmpty();
    }
}
