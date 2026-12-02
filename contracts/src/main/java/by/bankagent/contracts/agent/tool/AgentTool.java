package by.bankagent.contracts.agent.tool;

import java.util.Arrays;
import java.util.Optional;

import by.bankagent.contracts.agent.ReasoningTrace;
import by.bankagent.contracts.bankadapter.BalancesResponse;
import by.bankagent.contracts.bankadapter.ClientProfile;
import by.bankagent.contracts.forecast.ForecastResponse;
import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.contracts.payment.PaymentSearchResponse;
import by.bankagent.contracts.payment.PaymentSummaryResponse;
import by.bankagent.contracts.retrieval.ResolveCounterpartyResponse;

/**
 * Tools the model may call (architecture, section 5). There is no tool that signs a payment.
 * The JSON Schema of a tool's arguments is built from {@link #parametersType()}; a successful call
 * returns a {@link ToolResult} whose {@code data} is of {@link #dataType()}.
 */
public enum AgentTool {
    GET_CLIENT_PROFILE("get_client_profile", GetClientProfileParams.class, ClientProfile.class),
    GET_BALANCES("get_balances", GetBalancesParams.class, BalancesResponse.class),
    FIND_COUNTERPARTIES("find_counterparties", FindCounterpartiesParams.class, ResolveCounterpartyResponse.class),
    FIND_PAYMENTS("find_payments", FindPaymentsParams.class, PaymentSearchResponse.class),
    SUMMARIZE_PAYMENTS("summarize_payments", SummarizePaymentsParams.class, PaymentSummaryResponse.class),
    PREPARE_PAYMENT("prepare_payment", PreparePaymentParams.class, PaymentIntent.class),
    GET_PENDING_PAYMENT("get_pending_payment", GetPendingPaymentParams.class, PaymentIntent.class),
    CANCEL_PAYMENT("cancel_payment", CancelPaymentParams.class, PaymentIntent.class),
    REQUEST_OTP_DIALOG("request_otp_dialog", RequestOtpDialogParams.class, OtpDialogRequest.class),
    FORECAST_CASH_FLOW("forecast_cash_flow", ForecastCashFlowParams.class, ForecastResponse.class),
    GET_REASONING_TRACE("get_reasoning_trace", GetReasoningTraceParams.class, ReasoningTrace.class);

    private final String toolName;
    private final Class<? extends Record> parametersType;
    private final Class<? extends Record> dataType;

    AgentTool(String toolName, Class<? extends Record> parametersType, Class<? extends Record> dataType) {
        this.toolName = toolName;
        this.parametersType = parametersType;
        this.dataType = dataType;
    }

    public static Optional<AgentTool> byToolName(String toolName) {
        return Arrays.stream(values())
                .filter(tool -> tool.toolName.equals(toolName))
                .findFirst();
    }

    /** Name the model uses, for example {@code find_payments}. */
    public String toolName() {
        return toolName;
    }

    public Class<? extends Record> parametersType() {
        return parametersType;
    }

    /** Type of {@link ToolResult#data()}; for {@link #GET_PENDING_PAYMENT} the data is null when nothing is pending. */
    public Class<? extends Record> dataType() {
        return dataType;
    }
}
