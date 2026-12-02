package by.bankagent.agent.turn;

import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import by.bankagent.agent.support.Fakes;
import by.bankagent.agent.support.IntegrationTest;
import by.bankagent.agent.support.LlmScript;
import by.bankagent.contracts.agent.AgentReply;
import by.bankagent.contracts.agent.StepStatus;
import by.bankagent.contracts.agent.TurnStep;
import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.common.SourceRef;
import by.bankagent.contracts.llm.LlmFact;
import by.bankagent.contracts.payment.CurrencyPaymentSummary;
import by.bankagent.contracts.payment.PaymentSummaryCoverage;
import by.bankagent.contracts.payment.PaymentSummaryFilters;
import by.bankagent.contracts.payment.PaymentSummaryResponse;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** «Сколько я заплатил Альфе за прошлый месяц?»: the model passes filters, the totals come from the service. */
class PaymentTotalsTest extends IntegrationTest {

    private static final LocalDate NOV_1 = LocalDate.of(2026, 11, 1);
    private static final LocalDate NOV_30 = LocalDate.of(2026, 11, 30);

    @Test
    void howMuchDidIPayIsAnsweredFromTotalsOverTheWholeMatchingSet() throws Exception {
        fakes.answers(post(urlPathEqualTo(Fakes.SUMMARY)), new PaymentSummaryResponse(
                List.of(new CurrencyPaymentSummary("BYN", 150, Money.parse("11332.50"), Money.parse("75.55"))),
                new PaymentSummaryFilters("200000101", "ООО Альфа", NOV_1, NOV_30, null, null, null,
                        List.of(PaymentStatus.EXECUTED)),
                new PaymentSummaryCoverage(true, 154, 150, 150, 0, 10000),
                List.of(SourceRef.paymentDocumentList()), List.of()));
        LlmScript llm = llmScript()
                .thenCalls(LlmScript.call("call-1", "summarize_payments",
                        Map.of("counterparty", "Альфе", "dateFrom", "2026-11-01", "dateTo", "2026-11-30")))
                .thenAnswers(LlmScript.answer(
                        "С 01.11.2026 по 30.11.2026 вы заплатили ООО Альфа 11332.50 BYN: 150 исполненных платежей, "
                                + "в среднем 75.55 BYN. Посчитано по списку платёжных документов банка.",
                        new LlmFact("ООО Альфа, 01.11.2026-30.11.2026, исполненные: 150 платежей на 11332.50 BYN",
                                "call-1")));

        AgentReply reply = turn("Сколько я заплатил Альфе за прошлый месяц?");

        NEIGHBOURS.verify(1, postRequestedFor(urlPathEqualTo(Fakes.SUMMARY)).withRequestBody(equalToJson(
                "{\"counterparty\":\"Альфе\",\"dateFrom\":\"2026-11-01\",\"dateTo\":\"2026-11-30\"}", true, true)));
        assertThat(llm.requests().get(1).messages().getLast().content())
                .contains("\"total\":\"11332.50\"")
                .contains("\"average\":\"75.55\"")
                .contains("\"statuses\":[\"EXECUTED\"]")
                .contains("\"complete\":true");
        TurnStep totals = reply.steps().get(1);
        assertThat(totals.tool()).isEqualTo("summarize_payments");
        assertThat(totals.status()).isEqualTo(StepStatus.SUCCEEDED);
        assertThat(totals.summary()).isEqualTo("Итоги посчитаны сервисом по всем подходящим платежам из банка "
                + "(статусы: EXECUTED): BYN - платежей 150 на сумму 11332.50 BYN, в среднем 75.55 BYN");
        assertThat(totals.sources()).containsExactly(SourceRef.paymentDocumentList());
        assertThat(reply.facts()).singleElement().satisfies(fact -> {
            assertThat(fact.stepId()).isEqualTo(totals.stepId());
            assertThat(fact.sources()).containsExactly(SourceRef.paymentDocumentList());
        });
    }
}
