package by.bankagent.agent.eval.api;

import by.bankagent.agent.eval.EvalService;
import by.bankagent.contracts.agent.AgentProcessorApi;
import by.bankagent.contracts.agent.EvalRun;
import by.bankagent.contracts.agent.EvalRunList;
import by.bankagent.contracts.agent.EvalRunRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class EvalController {

    private final EvalService evals;

    EvalController(EvalService evals) {
        this.evals = evals;
    }

    @PostMapping(AgentProcessorApi.EVALS)
    @ResponseStatus(HttpStatus.ACCEPTED)
    EvalRun startRun(@Valid @RequestBody EvalRunRequest request) {
        return evals.start(request);
    }

    @GetMapping(AgentProcessorApi.EVALS)
    EvalRunList latestRuns() {
        return evals.latestRuns();
    }

    @GetMapping(AgentProcessorApi.EVAL)
    EvalRun run(@PathVariable String runId) {
        return evals.run(runId);
    }
}
