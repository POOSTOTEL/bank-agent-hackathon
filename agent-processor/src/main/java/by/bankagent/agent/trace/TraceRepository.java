package by.bankagent.agent.trace;

import by.bankagent.contracts.agent.AgentReply;
import by.bankagent.contracts.agent.AnswerFact;
import by.bankagent.contracts.agent.ReasoningTrace;
import by.bankagent.contracts.agent.StepStatus;
import by.bankagent.contracts.agent.StepType;
import by.bankagent.contracts.agent.TurnStatus;
import by.bankagent.contracts.agent.TurnStep;
import by.bankagent.contracts.agent.UiAction;
import by.bankagent.contracts.agent.tool.ToolError;
import by.bankagent.contracts.common.Assumption;
import by.bankagent.contracts.common.DataGap;
import by.bankagent.contracts.common.SourceRef;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** The trace of the agent's work: turns, their steps and the calls of the model. */
@Repository
public class TraceRepository {

    private static final String RUNNING = "RUNNING";

    private static final TypeReference<Map<String, Object>> JSON_OBJECT = new TypeReference<>() {
    };
    private static final TypeReference<List<SourceRef>> SOURCES = new TypeReference<>() {
    };
    private static final TypeReference<List<FoundReference>> REFERENCES = new TypeReference<>() {
    };

    private static final String STEP_COLUMNS = """
            step_id, number, type, tool, tool_call_id, arguments::text as arguments, summary, sources::text as sources,
            status, error::text as error, found_references::text as found_references, duration_ms
            """;

    private final JdbcClient jdbc;
    private final JsonMapper json;

    public TraceRepository(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public void startTurn(TurnStart turn) {
        jdbc.sql("""
                        insert into agent_turn (turn_id, chat_id, client_id, kind, user_text, status, model_profile, created_at)
                        values (:turnId, :chatId, :clientId, :kind, :userText, :status, :modelProfile, :createdAt)
                        """)
                .param("turnId", turn.turnId())
                .param("chatId", turn.chatId())
                .param("clientId", turn.clientId())
                .param("kind", turn.kind().name())
                .param("userText", turn.userText())
                .param("status", RUNNING)
                .param("modelProfile", turn.modelProfile())
                .param("createdAt", timestamp(turn.createdAt()))
                .update();
    }

    public void saveStep(String turnId, String chatId, RecordedStep recorded, Instant createdAt) {
        TurnStep step = recorded.step();
        jdbc.sql("""
                        insert into agent_step (step_id, turn_id, chat_id, number, type, tool, tool_call_id, arguments,
                                                summary, sources, status, error, found_references, duration_ms, created_at)
                        values (:stepId, :turnId, :chatId, :number, :type, :tool, :toolCallId, cast(:arguments as jsonb),
                                :summary, cast(:sources as jsonb), :status, cast(:error as jsonb),
                                cast(:references as jsonb), :durationMs, :createdAt)
                        """)
                .param("stepId", step.stepId())
                .param("turnId", turnId)
                .param("chatId", chatId)
                .param("number", step.number())
                .param("type", step.type().name())
                .param("tool", step.tool())
                .param("toolCallId", recorded.toolCallId())
                .param("arguments", json.writeValueAsString(step.arguments()))
                .param("summary", step.summary())
                .param("sources", json.writeValueAsString(step.sources()))
                .param("status", step.status().name())
                .param("error", step.error() == null ? null : json.writeValueAsString(step.error()))
                .param("references", json.writeValueAsString(recorded.references()))
                .param("durationMs", step.durationMs())
                .param("createdAt", timestamp(createdAt))
                .update();
    }

    /** Stores the answer of the turn; its steps are already in the trace. */
    public void finishTurn(AgentReply reply, Instant finishedAt) {
        StoredReply stored = new StoredReply(
                reply.text(), reply.facts(), reply.assumptions(), reply.gaps(), reply.missing(),
                reply.clarificationReason(), reply.actions());
        jdbc.sql("""
                        update agent_turn
                        set status = :status, reply = cast(:reply as jsonb), model_profile = :modelProfile,
                            error_code = :errorCode, finished_at = :finishedAt
                        where turn_id = :turnId
                        """)
                .param("status", reply.status().name())
                .param("reply", json.writeValueAsString(stored))
                .param("modelProfile", reply.modelProfile())
                .param("errorCode", reply.errorCode())
                .param("finishedAt", timestamp(finishedAt))
                .param("turnId", reply.turnId())
                .update();
    }

    public void saveLlmCall(LlmCallRecord call) {
        jdbc.sql("""
                        insert into llm_call (call_id, turn_id, chat_id, step_number, profile, model, prompt_version, request,
                                              response, prompt_tokens, completion_tokens, latency_ms, outcome, error_code,
                                              created_at)
                        values (:callId, :turnId, :chatId, :stepNumber, :profile, :model, :promptVersion,
                                cast(:request as jsonb), cast(:response as jsonb), :promptTokens, :completionTokens,
                                :latencyMs, :outcome, :errorCode, :createdAt)
                        """)
                .param("callId", UUID.randomUUID())
                .param("turnId", call.turnId())
                .param("chatId", call.chatId())
                .param("stepNumber", call.stepNumber())
                .param("profile", call.profile())
                .param("model", call.model())
                .param("promptVersion", call.promptVersion())
                .param("request", json.writeValueAsString(call.request()))
                .param("response", call.response() == null ? null : json.writeValueAsString(call.response()))
                .param("promptTokens", call.promptTokens())
                .param("completionTokens", call.completionTokens())
                .param("latencyMs", call.latencyMs())
                .param("outcome", call.outcome().name())
                .param("errorCode", call.errorCode())
                .param("createdAt", timestamp(call.createdAt()))
                .update();
    }

    /** The answer of a finished turn with its steps. */
    public Optional<AgentReply> findReply(String turnId) {
        return jdbc.sql(turnQuery("turn_id = :turnId"))
                .param("turnId", turnId)
                .query(this::turnRow)
                .optional()
                .map(this::withSteps)
                .map(ReasoningTrace::reply);
    }

    /** The latest finished turn of the chat that answered a user message. */
    public Optional<ReasoningTrace> latestUserTurn(String chatId) {
        return jdbc.sql(turnQuery("chat_id = :chatId and kind = :kind") + " order by created_at desc limit 1")
                .param("chatId", chatId)
                .param("kind", TurnKind.USER_MESSAGE.name())
                .query(this::turnRow)
                .optional()
                .map(this::withSteps);
    }

    public Optional<TurnStep> findStep(String chatId, String stepId) {
        return jdbc.sql("select " + STEP_COLUMNS + " from agent_step where step_id = :stepId and chat_id = :chatId")
                .param("stepId", stepId)
                .param("chatId", chatId)
                .query(this::stepRow)
                .optional()
                .map(RecordedStep::step);
    }

    /** The newest steps of the chat that found something, oldest first. */
    public List<RecordedStep> latestStepsWithReferences(String chatId, int limit) {
        List<RecordedStep> newestFirst = jdbc.sql("select " + STEP_COLUMNS + """
                        from agent_step
                        where chat_id = :chatId and found_references <> '[]'::jsonb
                        order by created_at desc, number desc
                        limit :limit
                        """)
                .param("chatId", chatId)
                .param("limit", limit)
                .query(this::stepRow)
                .list();
        return newestFirst.reversed();
    }

    private static String turnQuery(String condition) {
        return """
                select turn_id, user_text, status, reply::text as reply, model_profile, error_code, created_at
                from agent_turn
                where finished_at is not null and\s""" + condition;
    }

    private ReasoningTrace withSteps(ReasoningTrace turn) {
        List<TurnStep> steps = jdbc.sql("select " + STEP_COLUMNS + " from agent_step where turn_id = :turnId order by number")
                .param("turnId", turn.reply().turnId())
                .query(this::stepRow)
                .list()
                .stream()
                .map(RecordedStep::step)
                .toList();
        AgentReply reply = turn.reply();
        return new ReasoningTrace(turn.userText(), new AgentReply(
                reply.turnId(), reply.status(), reply.text(), reply.facts(), reply.assumptions(), reply.gaps(),
                reply.missing(), reply.clarificationReason(), steps, reply.actions(), reply.modelProfile(),
                reply.errorCode(), reply.createdAt()));
    }

    private ReasoningTrace turnRow(ResultSet row, int rowNumber) throws SQLException {
        StoredReply stored = json.readValue(row.getString("reply"), StoredReply.class);
        AgentReply reply = new AgentReply(
                row.getString("turn_id"),
                TurnStatus.valueOf(row.getString("status")),
                stored.text(), stored.facts(), stored.assumptions(), stored.gaps(), stored.missing(),
                stored.clarificationReason(), List.of(), stored.actions(),
                row.getString("model_profile"),
                row.getString("error_code"),
                row.getObject("created_at", OffsetDateTime.class).toInstant());
        String userText = row.getString("user_text");
        return new ReasoningTrace(userText == null ? "" : userText, reply);
    }

    private RecordedStep stepRow(ResultSet row, int rowNumber) throws SQLException {
        String error = row.getString("error");
        TurnStep step = new TurnStep(
                row.getString("step_id"),
                row.getInt("number"),
                StepType.valueOf(row.getString("type")),
                row.getString("tool"),
                json.readValue(row.getString("arguments"), JSON_OBJECT),
                row.getString("summary"),
                json.readValue(row.getString("sources"), SOURCES),
                StepStatus.valueOf(row.getString("status")),
                error == null ? null : json.readValue(error, ToolError.class),
                row.getLong("duration_ms"));
        return new RecordedStep(
                step, row.getString("tool_call_id"), json.readValue(row.getString("found_references"), REFERENCES));
    }

    private static OffsetDateTime timestamp(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    private record StoredReply(
            String text,
            List<AnswerFact> facts,
            List<Assumption> assumptions,
            List<DataGap> gaps,
            List<String> missing,
            @Nullable String clarificationReason,
            List<UiAction> actions) {
    }
}
