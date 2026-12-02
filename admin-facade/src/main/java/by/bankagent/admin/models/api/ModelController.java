package by.bankagent.admin.models.api;

import by.bankagent.admin.models.AgentModelsClient;
import by.bankagent.contracts.agent.EvalRun;
import by.bankagent.contracts.agent.EvalRunList;
import by.bankagent.contracts.agent.EvalRunRequest;
import by.bankagent.contracts.llm.ModelProfileList;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Model profiles and model comparison runs; both belong to {@code agent-processor}. */
@RestController
@RequestMapping("/api/admin/v1")
class ModelController {

    private final AgentModelsClient agent;

    ModelController(AgentModelsClient agent) {
        this.agent = agent;
    }

    @GetMapping("/models")
    ModelProfileList models() {
        return agent.modelProfiles();
    }

    @PostMapping("/evals")
    @ResponseStatus(HttpStatus.ACCEPTED)
    EvalRun startEvalRun(@Valid @RequestBody EvalRunRequest request) {
        return agent.startEvalRun(request);
    }

    @GetMapping("/evals")
    EvalRunList evalRuns() {
        return agent.evalRuns();
    }

    @GetMapping("/evals/{runId}")
    EvalRun evalRun(@PathVariable String runId) {
        return agent.evalRun(runId);
    }
}
