package by.bankagent.agent.eval;

import by.bankagent.agent.text.AgentMessages;
import by.bankagent.contracts.agent.AgentErrorCode;
import by.bankagent.contracts.agent.EvalRun;
import by.bankagent.contracts.agent.EvalRunList;
import by.bankagent.contracts.agent.EvalRunRequest;
import by.bankagent.platform.error.ApiException;
import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;

/** Starts model comparison runs in the background and reads their state. */
@Service
public class EvalService {

    /** Runs shown in the list; older ones stay available by id. */
    private static final int LISTED_RUNS = 50;

    private final EvalRepository repository;
    private final EvalRunner runner;
    private final ScenarioCatalog catalog;
    private final TaskExecutor runExecutor;
    private final AgentMessages messages;
    private final Clock clock;

    EvalService(
            EvalRepository repository,
            EvalRunner runner,
            ScenarioCatalog catalog,
            @Qualifier(EvalConfiguration.RUN_EXECUTOR) TaskExecutor runExecutor,
            AgentMessages messages,
            Clock clock) {
        this.repository = repository;
        this.runner = runner;
        this.catalog = catalog;
        this.runExecutor = runExecutor;
        this.messages = messages;
        this.clock = clock;
    }

    /** Registers the run and returns at once; the run itself is executed by a background thread. */
    public EvalRun start(EvalRunRequest request) {
        String runId = UUID.randomUUID().toString();
        List<String> profiles = request.profiles().stream().distinct().toList();
        repository.create(runId, profiles, catalog.scenarios().size(), clock.instant());
        EvalRun queued = run(runId);
        Locale language = messages.locale();
        runExecutor.execute(() -> runner.run(runId, profiles, language));
        return queued;
    }

    public EvalRun run(String runId) {
        return repository.find(runId).orElseThrow(() -> new ApiException(AgentErrorCode.EVAL_RUN_NOT_FOUND));
    }

    public EvalRunList latestRuns() {
        return new EvalRunList(repository.latest(LISTED_RUNS));
    }
}
