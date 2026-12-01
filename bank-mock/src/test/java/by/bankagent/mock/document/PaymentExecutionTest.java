package by.bankagent.mock.document;

import static by.bankagent.mock.support.BankRequests.asClient;
import static by.bankagent.mock.support.PaymentFlow.VASIN;
import static by.bankagent.mock.support.PaymentFlow.VASIN_ACCOUNT;
import static by.bankagent.mock.support.PaymentFlow.in;
import static by.bankagent.mock.support.PaymentFlow.requisite;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import java.time.Duration;

import by.bankagent.mock.MockState;
import by.bankagent.mock.support.BankMockTest;
import by.bankagent.mock.support.MutableClock;
import by.bankagent.mock.support.PaymentFlow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@BankMockTest
class PaymentExecutionTest {

    private static final long MINSKENERGO = 2000000032L;
    private static final String MINSKENERGO_ACCOUNT_110 = "BY02BPSB30121962223439330121";
    private static final String MINSKENERGO_ACCOUNT_95 = "BY02BPSB30121865434563352010";
    private static final long NEFTEKHIM = 2000000030L;

    @Autowired
    private MockMvc mvc;
    @Autowired
    private MockState mockState;
    @Autowired
    private MutableClock clock;
    @Autowired
    private PaymentExecutor executor;

    private PaymentFlow flow;

    @BeforeEach
    void startFromSeedData() {
        mockState.reset();
        clock.reset();
        flow = new PaymentFlow(mvc);
    }

    @Test
    void leavesDocumentAcceptedUntilExecutionDelayPasses() throws Exception {
        long id = flow.accepted(VASIN, VASIN_ACCOUNT, "1250.00");

        clock.advance(Duration.ofMillis(4_999));
        executor.executeDue();

        flow.list(VASIN).andExpect(jsonPath(in(id, "status.id")).value(17020));
        balance(VASIN, VASIN_ACCOUNT).andExpect(jsonPath("$.balance").value("24950.00"));
    }

    @Test
    void executesDocumentAndDebitsPayerAccountOnceDelayPasses() throws Exception {
        long id = flow.accepted(VASIN, VASIN_ACCOUNT, "1250.00");

        clock.advance(Duration.ofSeconds(5));
        executor.executeDue();

        flow.list(VASIN)
                .andExpect(jsonPath(in(id, "status.id")).value(17041))
                .andExpect(jsonPath(in(id, "status.name")).value("Исполнен"))
                .andExpect(jsonPath(in(id, "status.businessDescription"), contains(nullValue())))
                .andExpect(jsonPath(requisite(id, "COMMON_COLUMNS_DATE_RECEIVED")).value("01.12.2026 12:00:00"))
                .andExpect(jsonPath(requisite(id, "COMMON_COLUMNS_DATE_EXECUTION")).value("01.12.2026 12:00:05"))
                .andExpect(jsonPath(requisite(id, "COMMON_COLUMNS_DOC_REFERENCE")).value("IFT00000" + id));
        balance(VASIN, VASIN_ACCOUNT).andExpect(jsonPath("$.balance").value("23700.00"));
    }

    @Test
    void debitsAccountOnlyOnceWhenExecutorRunsAgain() throws Exception {
        flow.accepted(VASIN, VASIN_ACCOUNT, "1250.00");
        clock.advance(Duration.ofSeconds(5));

        executor.executeDue();
        executor.executeDue();

        balance(VASIN, VASIN_ACCOUNT).andExpect(jsonPath("$.balance").value("23700.00"));
    }

    @Test
    void executesPaymentForWholeBalance() throws Exception {
        long id = flow.accepted(MINSKENERGO, MINSKENERGO_ACCOUNT_95, "95.00");

        clock.advance(Duration.ofSeconds(5));
        executor.executeDue();

        flow.list(MINSKENERGO).andExpect(jsonPath(in(id, "status.id")).value(17041));
        balance(MINSKENERGO, MINSKENERGO_ACCOUNT_95).andExpect(jsonPath("$.balance").value("0.00"));
    }

    @Test
    void rejectsDocumentWhenFundsAreInsufficient() throws Exception {
        long id = flow.accepted(MINSKENERGO, MINSKENERGO_ACCOUNT_110, "110.01");

        clock.advance(Duration.ofSeconds(5));
        executor.executeDue();

        flow.list(MINSKENERGO)
                .andExpect(jsonPath(in(id, "status.id")).value(17050))
                .andExpect(jsonPath(in(id, "status.name")).value("Отклонен"))
                .andExpect(jsonPath(in(id, "status.iconName")).value("Error"))
                .andExpect(jsonPath(in(id, "status.statusColor")).value("#E5484D"))
                .andExpect(jsonPath(in(id, "status.businessDescription"))
                        .value("Недостаточно средств на счете " + MINSKENERGO_ACCOUNT_110))
                .andExpect(jsonPath(requisite(id, "COMMON_COLUMNS_DATE_EXECUTION"), empty()))
                .andExpect(jsonPath(requisite(id, "COMMON_COLUMNS_DOC_REFERENCE"), empty()));
        balance(MINSKENERGO, MINSKENERGO_ACCOUNT_110).andExpect(jsonPath("$.balance").value("110.00"));
    }

    @Test
    void rejectsDocumentWhenBankHasNoBalanceForPayerAccount() throws Exception {
        String accountWithoutBalance = "BY12BPSB30121962750139330014";
        long id = flow.accepted(NEFTEKHIM, accountWithoutBalance, "10.00");

        clock.advance(Duration.ofSeconds(5));
        executor.executeDue();

        flow.list(NEFTEKHIM)
                .andExpect(jsonPath(in(id, "status.id")).value(17050))
                .andExpect(jsonPath(in(id, "status.businessDescription"))
                        .value("По счету " + accountWithoutBalance + " нет данных об остатке"));
    }

    @Test
    void debitsOnlyPayersBalanceWhenAccountNumberIsSharedByTwoClients() throws Exception {
        flow.accepted(NEFTEKHIM, VASIN_ACCOUNT, "450.00");

        clock.advance(Duration.ofSeconds(5));
        executor.executeDue();

        balance(NEFTEKHIM, VASIN_ACCOUNT).andExpect(jsonPath("$.balance").value("118000.00"));
        balance(VASIN, VASIN_ACCOUNT).andExpect(jsonPath("$.balance").value("24950.00"));
    }

    @Test
    void executesEachDocumentWhenItsOwnDelayPasses() throws Exception {
        long early = flow.accepted(VASIN, VASIN_ACCOUNT, "100.00");
        clock.advance(Duration.ofSeconds(3));
        long late = flow.accepted(VASIN, VASIN_ACCOUNT, "200.00");

        clock.advance(Duration.ofSeconds(2));
        executor.executeDue();

        flow.list(VASIN)
                .andExpect(jsonPath(in(early, "status.id")).value(17041))
                .andExpect(jsonPath(in(late, "status.id")).value(17020));
        balance(VASIN, VASIN_ACCOUNT).andExpect(jsonPath("$.balance").value("24850.00"));
    }

    private ResultActions balance(long clientId, String account) throws Exception {
        return mvc.perform(asClient(clientId, get("/api/v1/accounts/" + account + "/balance")));
    }
}
