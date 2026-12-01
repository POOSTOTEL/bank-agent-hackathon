package by.bankagent.agent.tool;

import by.bankagent.agent.client.ForecastClient;
import by.bankagent.agent.text.AgentMessages;
import by.bankagent.contracts.agent.tool.AgentTool;
import by.bankagent.contracts.agent.tool.ForecastCashFlowParams;
import by.bankagent.contracts.agent.tool.ToolResult;
import by.bankagent.contracts.common.SourceRef;
import by.bankagent.contracts.forecast.ForecastRequest;
import by.bankagent.contracts.forecast.ForecastResponse;
import java.util.List;
import org.springframework.stereotype.Component;

/** The numbers are computed by {@code forecast-processor}; the model only retells them. */
@Component
class ForecastTool implements ToolHandler<ForecastCashFlowParams> {

    private final ForecastClient forecasts;
    private final AgentMessages messages;

    ForecastTool(ForecastClient forecasts, AgentMessages messages) {
        this.forecasts = forecasts;
        this.messages = messages;
    }

    @Override
    public AgentTool tool() {
        return AgentTool.FORECAST_CASH_FLOW;
    }

    @Override
    public ToolOutcome execute(ForecastCashFlowParams parameters, ToolCallContext context) {
        ForecastResponse forecast = forecasts.forecast(context.clientId(), new ForecastRequest(
                parameters.horizonDays(), parameters.horizonDate(), parameters.account(), parameters.plannedPayments()));
        List<SourceRef> sources = forecast.facts().stream()
                .flatMap(fact -> fact.sources().stream())
                .distinct()
                .toList();
        return ToolOutcome.of(ToolResult.success(forecast, sources, List.of()), summary(forecast));
    }

    private String summary(ForecastResponse forecast) {
        String summary = messages.text("tool.summary.forecast",
                forecast.horizonTo().toString(), forecast.currentBalance().toString(),
                forecast.totalExpectedDebits().toString(), forecast.projectedBalance().toString(), forecast.currency());
        String verdict = forecast.enough()
                ? messages.text("tool.summary.forecast.enough")
                : messages.text("tool.summary.forecast.shortfall", forecast.shortfall().toString(), forecast.currency());
        return summary + verdict;
    }
}
