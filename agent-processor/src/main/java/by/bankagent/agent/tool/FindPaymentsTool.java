package by.bankagent.agent.tool;

import by.bankagent.agent.client.PaymentClient;
import by.bankagent.agent.text.AgentMessages;
import by.bankagent.agent.trace.FoundReference;
import by.bankagent.agent.trace.ReferenceKind;
import by.bankagent.contracts.agent.tool.AgentTool;
import by.bankagent.contracts.agent.tool.FindPaymentsParams;
import by.bankagent.contracts.agent.tool.ToolResult;
import by.bankagent.contracts.bankadapter.Payment;
import by.bankagent.contracts.payment.PaymentSearchRequest;
import by.bankagent.contracts.payment.PaymentSearchResponse;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

@Component
class FindPaymentsTool implements ToolHandler<FindPaymentsParams> {

    private final PaymentClient payments;
    private final AgentMessages messages;

    FindPaymentsTool(PaymentClient payments, AgentMessages messages) {
        this.payments = payments;
        this.messages = messages;
    }

    @Override
    public AgentTool tool() {
        return AgentTool.FIND_PAYMENTS;
    }

    @Override
    public ToolOutcome execute(FindPaymentsParams parameters, ToolCallContext context) {
        PaymentSearchResponse found = payments.search(context.clientId(), new PaymentSearchRequest(
                parameters.counterparty(), parameters.dateFrom(), parameters.dateTo(), parameters.amountFrom(),
                parameters.amountTo(), parameters.purposeContains(), parameters.statuses(), parameters.sort(),
                parameters.limit()));
        String summary = found.payments().isEmpty()
                ? messages.text("tool.summary.payments.none")
                : messages.text("tool.summary.payments.found",
                        String.valueOf(found.totalMatched()), String.valueOf(found.payments().size()));
        List<FoundReference> references = found.payments().stream()
                .limit(ReferenceLimits.PER_STEP)
                .map(payment -> reference(payment, context.stepId()))
                .toList();
        return ToolOutcome.of(ToolResult.success(found, found.sources(), found.suggestions()), summary)
                .withReferences(references);
    }

    private static FoundReference reference(Payment payment, String stepId) {
        Map<String, Object> attributes = new LinkedHashMap<>();
        attributes.put("documentId", payment.documentId());
        attributes.put("status", payment.status().name());
        putIfPresent(attributes, "documentDate", payment.documentDate());
        putIfPresent(attributes, "amount", payment.amount());
        putIfPresent(attributes, "currency", payment.currency());
        putIfPresent(attributes, "recipientName", payment.recipientName());
        putIfPresent(attributes, "recipientUnp", payment.recipientUnp());
        putIfPresent(attributes, "purpose", payment.purpose());
        return new FoundReference(ReferenceKind.PAYMENT, stepId, attributes);
    }

    private static void putIfPresent(Map<String, Object> attributes, String name, @Nullable Object value) {
        if (value != null) {
            attributes.put(name, value.toString());
        }
    }
}
