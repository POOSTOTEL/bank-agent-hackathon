package by.bankagent.agent.tool;

import by.bankagent.agent.client.BankAdapterClient;
import by.bankagent.agent.text.AgentMessages;
import by.bankagent.contracts.agent.tool.AgentTool;
import by.bankagent.contracts.agent.tool.GetClientProfileParams;
import by.bankagent.contracts.agent.tool.ToolResult;
import by.bankagent.contracts.bankadapter.ClientProfile;
import by.bankagent.contracts.common.SourceRef;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
class ClientProfileTool implements ToolHandler<GetClientProfileParams> {

    private final BankAdapterClient bankAdapter;
    private final AgentMessages messages;

    ClientProfileTool(BankAdapterClient bankAdapter, AgentMessages messages) {
        this.bankAdapter = bankAdapter;
        this.messages = messages;
    }

    @Override
    public AgentTool tool() {
        return AgentTool.GET_CLIENT_PROFILE;
    }

    @Override
    public ToolOutcome execute(GetClientProfileParams parameters, ToolCallContext context) {
        ClientProfile profile = bankAdapter.profile(context.clientId());
        String summary = messages.text("tool.summary.profile", profile.name(), String.valueOf(profile.accounts().size()));
        return ToolOutcome.of(
                ToolResult.success(profile, List.of(SourceRef.clientProfile(context.clientId())), List.of()), summary);
    }
}
