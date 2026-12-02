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
import by.bankagent.contracts.payment.PaymentIntentStatus;
import by.bankagent.contracts.payment.PaymentProcessorApi;
import by.bankagent.contracts.payment.PreparePaymentRequest;
import by.bankagent.platform.error.ApiException;
import by.bankagent.platform.error.ErrorMessages;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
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
    private final PaymentIntents intents;
    private final AgentMessages messages;
    private final ErrorMessages errorMessages;
    private final JsonMapper json;

    PreparePaymentTool(
            PaymentClient payments, PaymentIntents intents, AgentMessages messages, ErrorMessages errorMessages,
            JsonMapper json) {
        this.payments = payments;
        this.intents = intents;
        this.messages = messages;
        this.errorMessages = errorMessages;
        this.json = json;
    }

    @Override
    public AgentTool tool() {
        return AgentTool.PREPARE_PAYMENT;
    }

    /**
     * A new intent supersedes the one the chat was waiting on: that one is reported as replaced, both in the
     * summary and as an effect, so that its card stops offering a confirmation.
     */
    @Override
    public ToolOutcome execute(PreparePaymentParams parameters, ToolCallContext context) {
        Money amount = parameters.amount();
        if (amount != null && StatedAmounts.negatedByUser(amount.amount(), context.userTexts())) {
            throw new ApiException(ToolFailureCode.NEGATIVE_AMOUNT_REQUESTED, amount.toString());
        }
        Optional<PaymentIntent> waiting = intents.pendingBeforePreparation(context);
        PaymentIntent intent;
        try {
            intent = payments.prepare(context.clientId(), new PreparePaymentRequest(
                    context.chatId(), parameters.basedOnDocumentId(), parameters.counterpartyId(),
                    parameters.counterpartyAccountChoice(), parameters.amount(), parameters.purpose(),
                    parameters.payerAccount(), currencyCode(parameters.currency()), context.turnId()));
        } catch (ApiException failure) {
            if (failure.hasCode(PaymentErrorCode.PAYMENT_CLARIFICATION_REQUIRED)) {
                return choiceRequired(failure, parameters, context);
            }
            if (failure.hasCode(PaymentErrorCode.PAYMENT_ALREADY_PREPARED_IN_TURN)) {
                return onePaymentPerTurn(failure);
            }
            throw failure;
        }
        Optional<PaymentIntent> replaced = waiting
                .filter(previous -> !previous.intentId().equals(intent.intentId()))
                .flatMap(previous -> intents.supersededState(context, previous.intentId()));
        String summary = summaryOf(intent);
        List<FoundReference> references = new ArrayList<>();
        if (replaced.isPresent()) {
            summary = summary + ". " + messages.text("payment.draft-replaced",
                    PaymentIntents.summaryArguments(replaced.get()));
            references.add(PaymentIntents.reference(replaced.get(), context.stepId()));
        }
        references.add(PaymentIntents.reference(intent, context.stepId()));
        return ToolOutcome.of(ToolResult.success(intent, PaymentIntents.sources(intent), List.of()), summary)
                .withReferences(references)
                .withIntentEffect(new IntentEffect(IntentEffectType.PREPARED, intent, replaced.orElse(null)));
    }

    /**
     * A repeated request of the turn gets the intent it prepared as it is now, possibly closed since: the summary
     * says what it actually is, never that a closed draft awaits confirmation.
     */
    private String summaryOf(PaymentIntent intent) {
        Object[] arguments = PaymentIntents.summaryArguments(intent);
        if (intent.status() == PaymentIntentStatus.AWAITING_CONFIRMATION) {
            return messages.text("tool.summary.payment.prepared", arguments);
        }
        return messages.text("tool.summary.payment.prepared-closed", arguments[0], arguments[1], arguments[2],
                messages.text("intent.status." + intent.status().name()));
    }

    /** The model writes the code as it likes; the service accepts an upper-case ISO 4217 code only. */
    private static @Nullable String currencyCode(@Nullable String currency) {
        return currency == null || currency.isBlank() ? null : currency.strip().toUpperCase(Locale.ROOT);
    }

    /**
     * The turn has already prepared a payment. The model is told what to do instead of retrying: answer about
     * the prepared one and leave the next payment to a separate message.
     */
    private ToolOutcome onePaymentPerTurn(ApiException failure) {
        return ToolOutcome.failed(new ToolError(
                failure.errorCode().code(), messages.text("tool.error.payment.one-per-turn"), false,
                failure.properties()));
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
