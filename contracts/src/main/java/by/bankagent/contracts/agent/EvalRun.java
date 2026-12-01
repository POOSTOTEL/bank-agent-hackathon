package by.bankagent.contracts.agent;

import java.time.Instant;
import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * A model comparison run. It executes only the first step of every scenario; tools are not run.
 *
 * @param scenarioCount number of reference scenarios in the run
 * @param results       one entry per profile; filled as profiles finish
 * @param failureReason set when {@code status} is {@link EvalRunStatus#FAILED}
 */
public record EvalRun(
        String runId,
        EvalRunStatus status,
        List<String> profiles,
        int scenarioCount,
        Instant startedAt,
        @Nullable Instant finishedAt,
        List<EvalModelResult> results,
        @Nullable String failureReason) {

    public EvalRun {
        profiles = List.copyOf(profiles);
        results = List.copyOf(results);
    }
}
