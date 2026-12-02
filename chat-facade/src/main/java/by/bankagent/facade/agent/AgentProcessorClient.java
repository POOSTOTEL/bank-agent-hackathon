package by.bankagent.facade.agent;

import by.bankagent.contracts.agent.AgentProcessorApi;
import by.bankagent.contracts.agent.AgentReply;
import by.bankagent.contracts.agent.DialogEventRequest;
import by.bankagent.contracts.agent.TurnRequest;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

/** The internal API of {@code agent-processor}. */
@HttpExchange
public interface AgentProcessorClient {

    @PostExchange(AgentProcessorApi.TURNS)
    AgentReply runTurn(@RequestBody TurnRequest request);

    @PostExchange(AgentProcessorApi.EVENTS)
    AgentReply reportEvent(@RequestBody DialogEventRequest request);
}
