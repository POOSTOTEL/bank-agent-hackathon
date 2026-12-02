package by.bankagent.agent.tool;

import by.bankagent.agent.client.PaymentClient;
import by.bankagent.agent.text.AgentMessages;
import by.bankagent.agent.trace.FoundReference;
import by.bankagent.agent.trace.ReferenceKind;
import by.bankagent.contracts.agent.tool.AgentTool;
import by.bankagent.contracts.agent.tool.PreparePaymentParams;
import by.bankagent.contracts.agent.tool.ToolError;
import by.bankagent.contracts.agent.tool.ToolResult;
import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.payment.PaymentErrorCode;
import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.contracts.payment.PaymentProcessorApi;
import by.bankagent.contracts.payment.PreparePaymentRequest;
import by.bankagent.platform.error.ApiException;
import by.bankagent.platform.error.ErrorMessages;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Prepares a draft and an intent awaiting confirmation. The model passes only a reference to the source
 * of the requisites; the recipient's name, UNP, bank and account are read from the bank by
 * {@code payment-processor}. Nothing is signed here.
 */
@Component
class PreparePaymentTool implements ToolHandler<PreparePaymentParams> {

    private static final TypeReference<Map<String, Object>> JSON_OBJECT = new TypeReference<>() {
    };

    private final PaymentClient payments;
    private final AgentMessages messages;
    private final ErrorMessages errorMessages;
    private final JsonMapper json;

    PreparePaymentTool(PaymentClient payments, AgentMessages messages, ErrorMessages errorMessages, JsonMapper json) {
        this.payments = payments;
        this.messages = messages;
        this.errorMessages = errorMessages;
        this.json = json;
    }

    @Override
    public AgentTool tool() {
        return AgentTool.PREPARE_PAYMENT;
    }

    @Override
    public ToolOutcome execute(PreparePaymentParams parameters, ToolCallContext context) {
        Money amount = parameters.amount();
        if (amount != null && StatedAmounts.negatedByUser(amount.amount(), context.userTexts())) {
            throw new ApiException(ToolFailureCode.NEGATIVE_AMOUNT_REQUESTED, amount.toString());
        }
        PaymentIntent intent;
        try {
            intent = payments.prepare(context.clientId(), new PreparePaymentRequest(
                    context.chatId(), parameters.basedOnDocumentId(), parameters.counterpartyId(),
                    parameters.counterpartyAccountChoice(), parameters.amount(), parameters.purpose(),
                    parameters.payerAccount()));
        } catch (ApiException failure) {
            if (failure.hasCode(PaymentErrorCode.PAYMENT_CLARIFICATION_REQUIRED)) {
                return choiceRequired(failure, parameters, context);
            }
            throw failure;
        }
        String summary = messages.text("tool.summary.payment.prepared", PaymentIntents.summaryArguments(intent));
        return ToolOutcome.of(ToolResult.success(intent, PaymentIntents.sources(intent), List.of()), summary)
                .withReferences(List.of(PaymentIntents.reference(intent, context.stepId())))
                .withIntentEffect(new IntentEffect(IntentEffectType.PREPARED, intent));
    }

    /** Keeps the offered options and the request, so that the next turn can repeat the call with the user's choice. */
    private ToolOutcome choiceRequired(ApiException failure, PreparePaymentParams parameters, ToolCallContext context) {
        Map<String, Object> attributes = new LinkedHashMap<>();
        attributes.put("request", json.convertValue(parameters, JSON_OBJECT));
        attributes.put(PaymentProcessorApi.PROBLEM_CLARIFICATIONS,
                failure.properties().getOrDefault(PaymentProcessorApi.PROBLEM_CLARIFICATIONS, List.of()));
        ToolError error = new ToolError(
                failure.errorCode().code(), errorMessages.detail(failure, messages.locale()),
                failure.errorCode().retryable(), failure.properties());
        return ToolOutcome.failed(error)
                .withReferences(List.of(new FoundReference(ReferenceKind.PAYMENT_CHOICE, context.stepId(), attributes)));
    }
}
