package by.bankagent.agent.eval;

import by.bankagent.contracts.agent.EvalModelResult;
import by.bankagent.contracts.agent.EvalRun;
import by.bankagent.contracts.agent.EvalRunStatus;
import by.bankagent.contracts.agent.EvalScenarioResult;
import by.bankagent.contracts.common.Money;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Repository
class EvalRepository {

    private static final TypeReference<List<String>> PROFILES = new TypeReference<>() {
    };
    private static final TypeReference<List<EvalScenarioResult>> SCENARIOS = new TypeReference<>() {
    };

    private static final String RUN_COLUMNS =
            "run_id, status, profiles::text as profiles, scenario_count, started_at, finished_at, failure_reason";
    private static final String RESULT_COLUMNS = """
            run_id, profile, model, scenario_count, tool_accuracy, argument_accuracy, latency_p50_ms, latency_p95_ms,
            prompt_tokens, completion_tokens, cost, cost_currency, failures
            """;

    private final JdbcClient jdbc;
    private final JsonMapper json;

    EvalRepository(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    void create(String runId, List<String> profiles, int scenarioCount, Instant startedAt) {
        jdbc.sql("""
                        insert into eval_run (run_id, status, profiles, scenario_count, started_at)
                        values (:runId, :status, cast(:profiles as jsonb), :scenarioCount, :startedAt)
                        """)
                .param("runId", runId)
                .param("status", EvalRunStatus.QUEUED.name())
                .param("profiles", json.writeValueAsString(profiles))
                .param("scenarioCount", scenarioCount)
                .param("startedAt", timestamp(startedAt))
                .update();
    }

    void markRunning(String runId) {
        jdbc.sql("update eval_run set status = :status where run_id = :runId")
                .param("status", EvalRunStatus.RUNNING.name())
                .param("runId", runId)
                .update();
    }

    void saveResult(String runId, EvalModelResult result) {
        Money cost = result.cost();
        jdbc.sql("""
                        insert into eval_result (run_id, profile, model, scenario_count, tool_accuracy, argument_accuracy,
                                                 latency_p50_ms, latency_p95_ms, prompt_tokens, completion_tokens, cost,
                                                 cost_currency, failures, scenarios)
                        values (:runId, :profile, :model, :scenarioCount, :toolAccuracy, :argumentAccuracy, :latencyP50,
                                :latencyP95, :promptTokens, :completionTokens, :cost, :costCurrency, :failures,
                                cast(:scenarios as jsonb))
                        """)
                .param("runId", runId)
                .param("profile", result.profile())
                .param("model", result.model())
                .param("scenarioCount", result.scenarioCount())
                .param("toolAccuracy", result.toolAccuracy())
                .param("argumentAccuracy", result.argumentAccuracy())
                .param("latencyP50", result.latencyP50Ms())
                .param("latencyP95", result.latencyP95Ms())
                .param("promptTokens", result.promptTokens())
                .param("completionTokens", result.completionTokens())
                .param("cost", cost == null ? null : cost.amount())
                .param("costCurrency", result.costCurrency())
                .param("failures", result.failures())
                .param("scenarios", json.writeValueAsString(result.scenarios()))
                .update();
    }

    void finish(String runId, EvalRunStatus status, Instant finishedAt, @Nullable String failureReason) {
        jdbc.sql("""
                        update eval_run set status = :status, finished_at = :finishedAt, failure_reason = :failureReason
                        where run_id = :runId
                        """)
                .param("status", status.name())
                .param("finishedAt", timestamp(finishedAt))
                .param("failureReason", failureReason)
                .param("runId", runId)
                .update();
    }

    /** The run with the per-scenario breakdown of every finished profile. */
    Optional<EvalRun> find(String runId) {
        List<EvalModelResult> results = jdbc.sql("select " + RESULT_COLUMNS + """
                        , scenarios::text as scenarios from eval_result where run_id = :runId order by profile
                        """)
                .param("runId", runId)
                .query((row, rowNumber) -> result(row, json.readValue(row.getString("scenarios"), SCENARIOS)))
                .list();
        return jdbc.sql("select " + RUN_COLUMNS + " from eval_run where run_id = :runId")
                .param("runId", runId)
                .query((row, rowNumber) -> run(row, results))
                .optional();
    }

    /** The newest runs first, with the metrics but without the per-scenario breakdown. */
    List<EvalRun> latest(int limit) {
        List<String> runIds = jdbc.sql("select run_id from eval_run order by started_at desc limit :limit")
                .param("limit", limit)
                .query(String.class)
                .list();
        if (runIds.isEmpty()) {
            return List.of();
        }
        Map<String, List<EvalModelResult>> results = jdbc
                .sql("select " + RESULT_COLUMNS + " from eval_result where run_id in (:runIds) order by profile")
                .param("runIds", runIds)
                .query((row, rowNumber) -> Map.entry(row.getString("run_id"), result(row, List.of())))
                .list()
                .stream()
                .collect(Collectors.groupingBy(Map.Entry::getKey, Collectors.mapping(Map.Entry::getValue, Collectors.toList())));
        return jdbc.sql("select " + RUN_COLUMNS + " from eval_run where run_id in (:runIds) order by started_at desc")
                .param("runIds", runIds)
                .query((row, rowNumber) -> run(row, results.getOrDefault(row.getString("run_id"), List.of())))
                .list();
    }

    private EvalRun run(ResultSet row, List<EvalModelResult> results) throws SQLException {
        OffsetDateTime finishedAt = row.getObject("finished_at", OffsetDateTime.class);
        return new EvalRun(
                row.getString("run_id"),
                EvalRunStatus.valueOf(row.getString("status")),
                json.readValue(row.getString("profiles"), PROFILES),
                row.getInt("scenario_count"),
                row.getObject("started_at", OffsetDateTime.class).toInstant(),
                finishedAt == null ? null : finishedAt.toInstant(),
                results,
                row.getString("failure_reason"));
    }

    private static EvalModelResult result(ResultSet row, List<EvalScenarioResult> scenarios) throws SQLException {
        BigDecimal cost = row.getBigDecimal("cost");
        return new EvalModelResult(
                row.getString("profile"),
                row.getString("model"),
                row.getInt("scenario_count"),
                row.getDouble("tool_accuracy"),
                row.getDouble("argument_accuracy"),
                row.getLong("latency_p50_ms"),
                row.getLong("latency_p95_ms"),
                row.getLong("prompt_tokens"),
                row.getLong("completion_tokens"),
                cost == null ? null : new Money(cost),
                row.getString("cost_currency"),
                row.getInt("failures"),
                scenarios);
    }

    private static OffsetDateTime timestamp(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
