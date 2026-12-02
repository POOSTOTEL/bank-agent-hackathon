package by.bankagent.contracts.agent;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;

import by.bankagent.contracts.agent.tool.AgentTool;
import by.bankagent.contracts.agent.tool.FindPaymentsParams;
import by.bankagent.contracts.agent.tool.ForecastCashFlowParams;
import by.bankagent.contracts.agent.tool.SummarizePaymentsParams;
import by.bankagent.contracts.agent.tool.ToolError;
import by.bankagent.contracts.agent.tool.ToolResult;
import by.bankagent.contracts.common.SourceRef;
import by.bankagent.contracts.forecast.ForecastRequest;
import by.bankagent.contracts.payment.PaymentIntent;
import by.bankagent.contracts.payment.PaymentSearchRequest;
import by.bankagent.contracts.payment.PaymentSummaryRequest;
import by.bankagent.contracts.payment.PaymentSummaryResponse;
import by.bankagent.contracts.support.Components;
import org.junit.jupiter.api.Test;

class AgentToolTest {

    /** The tool set of the architecture, section 5. */
    @Test
    void exposesExactlyTheToolsOfTheArchitecture() {
        assertThat(Arrays.stream(AgentTool.values()).map(AgentTool::toolName)).containsExactly(
                "get_client_profile",
                "get_balances",
                "find_counterparties",
                "find_payments",
                "summarize_payments",
                "prepare_payment",
                "get_pending_payment",
                "cancel_payment",
                "request_otp_dialog",
                "forecast_cash_flow",
                "get_reasoning_trace");
    }

    @Test
    void hasNoToolThatSignsOrConfirmsAPayment() {
        assertThat(AgentTool.values())
                .extracting(AgentTool::toolName)
                .noneMatch(name -> name.contains("sign") || name.contains("confirm") || name.contains("send"));
    }

    @Test
    void findsAToolByTheNameTheModelUses() {
        assertThat(AgentTool.byToolName("prepare_payment")).contains(AgentTool.PREPARE_PAYMENT);
        assertThat(AgentTool.byToolName("PREPARE_PAYMENT")).isEmpty();
        assertThat(AgentTool.byToolName("sign_payment")).isEmpty();
    }

    @Test
    void paymentToolsReturnTheIntent() {
        assertThat(List.of(AgentTool.PREPARE_PAYMENT, AgentTool.GET_PENDING_PAYMENT, AgentTool.CANCEL_PAYMENT))
                .allSatisfy(tool -> assertThat(tool.dataType()).isEqualTo(PaymentIntent.class));
    }

    @Test
    void findPaymentsParametersMirrorTheSearchRequest() {
        assertThat(Components.jsonNames(FindPaymentsParams.class))
                .isEqualTo(Components.jsonNames(PaymentSearchRequest.class));
    }

    @Test
    void summarizePaymentsParametersMirrorTheSummaryRequest() {
        assertThat(Components.jsonNames(SummarizePaymentsParams.class))
                .isEqualTo(Components.jsonNames(PaymentSummaryRequest.class));
        assertThat(AgentTool.SUMMARIZE_PAYMENTS.dataType()).isEqualTo(PaymentSummaryResponse.class);
    }

    @Test
    void forecastParametersMirrorTheForecastRequest() {
        assertThat(Components.jsonNames(ForecastCashFlowParams.class))
                .isEqualTo(Components.jsonNames(ForecastRequest.class));
    }

    @Test
    void failedToolResultCarriesOnlyTheError() {
        ToolError error = new ToolError("BANK_UNAVAILABLE", "Банк временно недоступен", true, null);

        ToolResult<PaymentIntent> result = ToolResult.failure(error);

        assertThat(result.data()).isNull();
        assertThat(result.sources()).isEmpty();
        assertThat(result.suggestions()).isEmpty();
        assertThat(result.error()).isEqualTo(error);
        assertThat(error.details()).isEmpty();
    }

    @Test
    void successfulToolResultHasNoError() {
        ToolResult<String> result = ToolResult.success("data", List.of(SourceRef.userRequest()), List.of());

        assertThat(result.data()).isEqualTo("data");
        assertThat(result.sources()).containsExactly(SourceRef.userRequest());
        assertThat(result.error()).isNull();
    }
}
