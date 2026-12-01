package by.bankagent.contracts.agent;

/** Paths of the internal API of {@code agent-processor}. */
public final class AgentProcessorApi {

    public static final String BASE_PATH = "/internal/v1";

    /** POST {@link TurnRequest}: {@link AgentReply}. */
    public static final String TURNS = BASE_PATH + "/turns";
    /** GET: {@link AgentReply} of a finished turn with its trace. */
    public static final String TURN = TURNS + "/{turnId}";
    /** POST {@link DialogEventRequest}: {@link AgentReply} holding the message to add to the chat. */
    public static final String EVENTS = BASE_PATH + "/events";
    /** GET: {@code ModelProfileList} as returned by {@code llm-service}. */
    public static final String MODEL_PROFILES = BASE_PATH + "/model-profiles";
    /** POST {@link EvalRunRequest}: 202 with {@link EvalRun}; GET: {@link EvalRunList}, newest first. */
    public static final String EVALS = BASE_PATH + "/evals";
    /** GET: {@link EvalRun} with the per-scenario breakdown. */
    public static final String EVAL = EVALS + "/{runId}";

    private AgentProcessorApi() {
    }
}
