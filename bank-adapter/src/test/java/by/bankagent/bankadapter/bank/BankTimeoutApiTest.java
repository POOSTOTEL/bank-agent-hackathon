package by.bankagent.bankadapter.bank;

import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.stubbing.Scenario.STARTED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import by.bankagent.bankadapter.support.BankAdapterApiTest;
import by.bankagent.bankadapter.support.BankJson;
import by.bankagent.contracts.audit.BankApiCallPayload;
import by.bankagent.contracts.common.BankOperation;
import com.github.tomakehurst.wiremock.client.WireMock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/**
 * Timeout tests get their own short read timeout so the other tests keep the default one: a cold first call on a
 * loaded machine must not be mistaken for a silent bank. A warm-up call keeps the client's first call out of the
 * measured attempts.
 */
@TestPropertySource(properties = "platform.http.clients.bank.read-timeout=" + BankTimeoutApiTest.READ_TIMEOUT_MS + "ms")
class BankTimeoutApiTest extends BankAdapterApiTest {

    static final int READ_TIMEOUT_MS = 2_000;
    private static final int SLOWER_THAN_READ_TIMEOUT_MS = 2 * READ_TIMEOUT_MS;
    private static final String PROFILE_URL = "/internal/v1/clients/" + CLIENT_ID;
    private static final String BANK_PROFILE_URL = "/api/v1/clients/" + CLIENT_ID;
    private static final String FLAKY = "flaky-bank";
    private static final String RECOVERED = "recovered";
    private static final int ATTEMPTS = 3;

    @BeforeEach
    void warmUpTheBankClient() throws Exception {
        BANK.stubFor(WireMock.get(BANK_PROFILE_URL).willReturn(okJson(BankJson.profile(CLIENT_ID, ACCOUNT))));
        mockMvc.perform(get(PROFILE_URL)).andExpect(status().isOk());
        BANK.resetAll();
        audit.clear();
    }

    @Test
    void repeatsTheCallAfterATimeout() throws Exception {
        BANK.stubFor(WireMock.get(BANK_PROFILE_URL).inScenario(FLAKY).whenScenarioStateIs(STARTED)
                .willReturn(okJson(BankJson.profile(CLIENT_ID, ACCOUNT)).withFixedDelay(SLOWER_THAN_READ_TIMEOUT_MS))
                .willSetStateTo(RECOVERED));
        BANK.stubFor(WireMock.get(BANK_PROFILE_URL).inScenario(FLAKY).whenScenarioStateIs(RECOVERED)
                .willReturn(okJson(BankJson.profile(CLIENT_ID, ACCOUNT))));

        mockMvc.perform(get(PROFILE_URL)).andExpect(status().isOk());

        BANK.verify(2, getRequestedFor(urlEqualTo(BANK_PROFILE_URL)));
        List<BankApiCallPayload> calls = audit.bankCalls();
        assertThat(calls).hasSize(2);
        BankApiCallPayload timedOut = calls.get(0);
        assertThat(timedOut.operation()).isEqualTo(BankOperation.CLIENT_PROFILE);
        assertThat(timedOut.httpStatus()).isNull();
        assertThat(timedOut.attempt()).isEqualTo(1);
        assertThat(timedOut.errorCode()).isEqualTo("BANK_TIMEOUT");
        assertThat(timedOut.durationMs()).isGreaterThanOrEqualTo(READ_TIMEOUT_MS - 100L)
                .isLessThan(SLOWER_THAN_READ_TIMEOUT_MS);
        BankApiCallPayload answered = calls.get(1);
        assertThat(answered.httpStatus()).isEqualTo(200);
        assertThat(answered.attempt()).isEqualTo(2);
        assertThat(answered.errorCode()).isNull();
    }

    @Test
    void reportsABankTimeoutWhenEveryAttemptTimedOut() throws Exception {
        BANK.stubFor(WireMock.get(BANK_PROFILE_URL)
                .willReturn(okJson(BankJson.profile(CLIENT_ID, ACCOUNT)).withFixedDelay(SLOWER_THAN_READ_TIMEOUT_MS)));

        mockMvc.perform(get(PROFILE_URL))
                .andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.code").value("BANK_TIMEOUT"))
                .andExpect(jsonPath("$.retryable").value(true))
                .andExpect(jsonPath("$.detail").value("Банк не ответил вовремя. Попробуйте повторить запрос через минуту."));

        BANK.verify(ATTEMPTS, getRequestedFor(urlEqualTo(BANK_PROFILE_URL)));
        assertThat(audit.bankCalls()).extracting(BankApiCallPayload::errorCode).containsOnly("BANK_TIMEOUT");
    }
}
