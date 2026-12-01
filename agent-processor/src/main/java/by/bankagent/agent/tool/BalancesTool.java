package by.bankagent.agent.tool;

import by.bankagent.agent.client.BankAdapterClient;
import by.bankagent.agent.text.AgentMessages;
import by.bankagent.contracts.agent.tool.AgentTool;
import by.bankagent.contracts.agent.tool.GetBalancesParams;
import by.bankagent.contracts.agent.tool.ToolResult;
import by.bankagent.contracts.bankadapter.BalancesResponse;
import by.bankagent.contracts.common.SourceRef;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
class BalancesTool implements ToolHandler<GetBalancesParams> {

    private final BankAdapterClient bankAdapter;
    private final AgentMessages messages;

    BalancesTool(BankAdapterClient bankAdapter, AgentMessages messages) {
        this.bankAdapter = bankAdapter;
        this.messages = messages;
    }

    @Override
    public AgentTool tool() {
        return AgentTool.GET_BALANCES;
    }

    @Override
    public ToolOutcome execute(GetBalancesParams parameters, ToolCallContext context) {
        BalancesResponse balances = bankAdapter.balances(context.clientId());
        List<SourceRef> sources = balances.balances().stream()
                .map(balance -> SourceRef.accountBalance(balance.account()))
                .toList();
        return ToolOutcome.of(ToolResult.success(balances, sources, List.of()), summary(balances));
    }

    private String summary(BalancesResponse balances) {
        String totals = balances.totals().stream()
                .map(total -> total.amount() + " " + total.currency())
                .collect(Collectors.joining(", "));
        String summary = messages.text("tool.summary.balances", String.valueOf(balances.balances().size()), totals);
        return balances.unavailable().isEmpty()
                ? summary
                : summary + messages.text("tool.summary.balances.unavailable", String.valueOf(balances.unavailable().size()));
    }
}
