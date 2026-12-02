package by.bankagent.admin.models;

import by.bankagent.contracts.agent.AgentProcessorApi;
import by.bankagent.contracts.agent.EvalRun;
import by.bankagent.contracts.agent.EvalRunList;
import by.bankagent.contracts.agent.EvalRunRequest;
import by.bankagent.contracts.llm.ModelProfileList;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

/** Model profiles and comparison runs of {@code agent-processor}. */
@HttpExchange
public interface AgentModelsClient {

    @GetExchange(AgentProcessorApi.MODEL_PROFILES)
    ModelProfileList modelProfiles();

    @PostExchange(AgentProcessorApi.EVALS)
    EvalRun startEvalRun(@RequestBody EvalRunRequest request);

    @GetExchange(AgentProcessorApi.EVALS)
    EvalRunList evalRuns();

    @GetExchange(AgentProcessorApi.EVAL)
    EvalRun evalRun(@PathVariable String runId);
}
