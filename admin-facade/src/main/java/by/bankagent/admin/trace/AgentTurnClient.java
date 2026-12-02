package by.bankagent.admin.trace;

import by.bankagent.contracts.agent.AgentProcessorApi;
import by.bankagent.contracts.agent.AgentReply;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

/** Reading of finished turns from {@code agent-processor}. */
@HttpExchange
public interface AgentTurnClient {

    @GetExchange(AgentProcessorApi.TURN)
    AgentReply turn(@PathVariable String turnId);
}
