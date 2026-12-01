package by.bankagent.facade.agent;

import by.bankagent.contracts.agent.AgentProcessorApi;
import by.bankagent.contracts.agent.AgentReply;
import by.bankagent.contracts.agent.DialogEventRequest;
import by.bankagent.contracts.agent.EvalRun;
import by.bankagent.contracts.agent.EvalRunList;
import by.bankagent.contracts.agent.EvalRunRequest;
import by.bankagent.contracts.agent.TurnRequest;
import by.bankagent.contracts.llm.ModelProfileList;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

/** The internal API of {@code agent-processor}. */
@HttpExchange
public interface AgentProcessorClient {

    @PostExchange(AgentProcessorApi.TURNS)
    AgentReply runTurn(@RequestBody TurnRequest request);

    @PostExchange(AgentProcessorApi.EVENTS)
    AgentReply reportEvent(@RequestBody DialogEventRequest request);

    @GetExchange(AgentProcessorApi.MODEL_PROFILES)
    ModelProfileList modelProfiles();

    @PostExchange(AgentProcessorApi.EVALS)
    EvalRun startEvalRun(@RequestBody EvalRunRequest request);

    @GetExchange(AgentProcessorApi.EVALS)
    EvalRunList evalRuns();

    @GetExchange(AgentProcessorApi.EVAL)
    EvalRun evalRun(@PathVariable String runId);
}
