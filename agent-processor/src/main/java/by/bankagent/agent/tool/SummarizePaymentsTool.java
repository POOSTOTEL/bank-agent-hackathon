package by.bankagent.agent.tool;

import by.bankagent.agent.client.PaymentClient;
import by.bankagent.agent.text.AgentMessages;
import by.bankagent.contracts.agent.tool.AgentTool;
import by.bankagent.contracts.agent.tool.SummarizePaymentsParams;
import by.bankagent.contracts.agent.tool.ToolResult;
import by.bankagent.contracts.payment.CurrencyPaymentSummary;
import by.bankagent.contracts.payment.PaymentSummaryCoverage;
import by.bankagent.contracts.payment.PaymentSummaryRequest;
import by.bankagent.contracts.payment.PaymentSummaryResponse;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Count, sum and average of payments. The numbers are computed by {@code payment-processor} over every matching
 * document; the model only retells them and never adds up the rows of {@code find_payments} itself.
 */
@Component
class SummarizePaymentsTool implements ToolHandler<SummarizePaymentsParams> {

    private final PaymentClient payments;
    private final AgentMessages messages;

    SummarizePaymentsTool(PaymentClient payments, AgentMessages messages) {
        this.payments = payments;
        this.messages = messages;
    }

    @Override
    public AgentTool tool() {
        return AgentTool.SUMMARIZE_PAYMENTS;
    }

    @Override
    public ToolOutcome execute(SummarizePaymentsParams parameters, ToolCallContext context) {
        PaymentSummaryResponse summary = payments.summarize(context.clientId(), new PaymentSummaryRequest(
                parameters.counterparty(), parameters.dateFrom(), parameters.dateTo(), parameters.amountFrom(),
                parameters.amountTo(), parameters.purposeContains(), parameters.statuses()));
        return ToolOutcome.of(ToolResult.success(summary, summary.sources(), summary.suggestions()), summary(summary));
    }

    private String summary(PaymentSummaryResponse summary) {
        if (summary.currencies().isEmpty()) {
            return messages.text("tool.summary.payments.totals.none");
        }
        String statuses = summary.filters().statuses().stream().map(Enum::name).collect(Collectors.joining(", "));
        String totals = summary.currencies().stream()
                .map(this::currency)
                .collect(Collectors.joining("; "));
        String text = messages.text("tool.summary.payments.totals", statuses, totals);
        PaymentSummaryCoverage coverage = summary.coverage();
        return coverage.complete()
                ? text
                : text + messages.text("tool.summary.payments.totals.incomplete",
                        String.valueOf(coverage.summarized()), String.valueOf(coverage.matched()));
    }

    private String currency(CurrencyPaymentSummary totals) {
        return messages.text("tool.summary.payments.totals.currency", totals.currency(),
                String.valueOf(totals.count()), totals.total().toString(), totals.average().toString());
    }
}
