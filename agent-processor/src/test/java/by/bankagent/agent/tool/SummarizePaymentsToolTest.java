package by.bankagent.agent.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.InstanceOfAssertFactories.MAP;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import by.bankagent.agent.client.PaymentClient;
import by.bankagent.agent.text.AgentMessages;
import by.bankagent.contracts.agent.tool.AgentTool;
import by.bankagent.contracts.agent.tool.SummarizePaymentsParams;
import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.common.SourceRef;
import by.bankagent.contracts.payment.CurrencyPaymentSummary;
import by.bankagent.contracts.payment.PaymentSummaryCoverage;
import by.bankagent.contracts.payment.PaymentSummaryFilters;
import by.bankagent.contracts.payment.PaymentSummaryRequest;
import by.bankagent.contracts.payment.PaymentSummaryResponse;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SummarizePaymentsToolTest {

    private static final long CLIENT_ID = 2000000020L;
    private static final LocalDate NOV_1 = LocalDate.of(2026, 11, 1);
    private static final LocalDate NOV_30 = LocalDate.of(2026, 11, 30);
    private static final ToolCallContext CONTEXT =
            new ToolCallContext(CLIENT_ID, "chat-1", "turn-1", "step-1", List.of("Сколько я заплатил Альфе?"));
    private static final PaymentSummaryFilters ALFA_NOVEMBER = new PaymentSummaryFilters(
            "200000101", "ООО Альфа", NOV_1, NOV_30, null, null, null, List.of(PaymentStatus.EXECUTED));

    private final PaymentClient payments = mock(PaymentClient.class);
    private final SummarizePaymentsTool tool = new SummarizePaymentsTool(payments, new AgentMessages());

    @Test
    void passesTheFiltersAndRetellsTheTotalsPerCurrencyWithTheirSource() {
        PaymentSummaryResponse totals = new PaymentSummaryResponse(
                List.of(totals("BYN", 150, "11332.50", "75.55"), totals("USD", 2, "400.00", "200.00")),
                ALFA_NOVEMBER, new PaymentSummaryCoverage(true, 154, 152, 152, 0, 10000),
                List.of(SourceRef.paymentDocumentList()), List.of());
        when(payments.summarize(eq(CLIENT_ID), any())).thenReturn(totals);

        ToolOutcome outcome = tool.execute(new SummarizePaymentsParams("Альфе", NOV_1, NOV_30, null, null, null, null),
                CONTEXT);

        verify(payments).summarize(CLIENT_ID, new PaymentSummaryRequest("Альфе", NOV_1, NOV_30, null, null, null, null));
        assertThat(outcome.succeeded()).isTrue();
        assertThat(outcome.result().data()).isEqualTo(totals);
        assertThat(outcome.result().sources()).containsExactly(SourceRef.paymentDocumentList());
        assertThat(outcome.summary()).isEqualTo("Итоги посчитаны сервисом по всем подходящим платежам из банка "
                + "(статусы: EXECUTED): BYN - платежей 150 на сумму 11332.50 BYN, в среднем 75.55 BYN; "
                + "USD - платежей 2 на сумму 400.00 USD, в среднем 200.00 USD");
    }

    @Test
    void saysWhenTheTotalsDoNotCoverEveryMatch() {
        when(payments.summarize(eq(CLIENT_ID), any())).thenReturn(new PaymentSummaryResponse(
                List.of(totals("BYN", 3, "12.00", "4.00")), ALFA_NOVEMBER,
                new PaymentSummaryCoverage(false, 6, 5, 3, 0, 3), List.of(SourceRef.paymentDocumentList()),
                List.of()));

        ToolOutcome outcome = tool.execute(new SummarizePaymentsParams(null, null, null, null, null, null, null),
                CONTEXT);

        assertThat(outcome.summary()).endsWith("; итог неполный: учтено 3 из 5 подходящих документов");
    }

    @Test
    void emptySetIsNotPresentedAsAZeroTotal() {
        when(payments.summarize(eq(CLIENT_ID), any())).thenReturn(new PaymentSummaryResponse(List.of(),
                ALFA_NOVEMBER, new PaymentSummaryCoverage(true, 10, 0, 0, 0, 10000),
                List.of(SourceRef.paymentDocumentList()), List.of()));

        ToolOutcome outcome = tool.execute(new SummarizePaymentsParams(null, null, null, null, null, null, null),
                CONTEXT);

        assertThat(outcome.summary()).isEqualTo("Платежей по заданным условиям нет, итог не посчитан");
    }

    @Test
    void theModelSeesTheToolWithEveryFilterDescribed() {
        Map<String, Object> schema = new ToolCatalog().schema(AgentTool.SUMMARIZE_PAYMENTS);

        assertThat(new ToolCatalog().definitions())
                .anySatisfy(definition -> {
                    assertThat(definition.name()).isEqualTo("summarize_payments");
                    assertThat(definition.description()).contains("EXECUTED").contains("find_payments");
                });
        assertThat(schema).extractingByKey("properties").asInstanceOf(MAP)
                .containsOnlyKeys("counterparty", "dateFrom", "dateTo", "amountFrom", "amountTo", "purposeContains",
                        "statuses");
        assertThat(tool.tool()).isEqualTo(AgentTool.SUMMARIZE_PAYMENTS);
    }

    private static CurrencyPaymentSummary totals(String currency, int count, String total, String average) {
        return new CurrencyPaymentSummary(currency, count, Money.parse(total), Money.parse(average));
    }
}
