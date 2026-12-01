package by.bankagent.agent.client;

import by.bankagent.contracts.llm.AgentStepRequest;
import by.bankagent.contracts.llm.AgentStepResponse;
import by.bankagent.contracts.llm.LlmServiceApi;
import by.bankagent.contracts.llm.ModelProfileList;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

@HttpExchange
public interface LlmServiceClient {

    @PostExchange(LlmServiceApi.AGENT_STEP)
    AgentStepResponse agentStep(@RequestBody AgentStepRequest request);

    @GetExchange(LlmServiceApi.MODELS)
    ModelProfileList models();
}
