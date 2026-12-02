package by.bankagent.contracts.llm;

/** Paths of {@code llm-service}; the full schema is {@code contracts/openapi/llm-service.yaml}. */
public final class LlmServiceApi {

    public static final String BASE_PATH = "/v1";

    /** POST {@link AgentStepRequest}: {@link AgentStepResponse}. */
    public static final String AGENT_STEP = BASE_PATH + "/agent/step";
    /** POST {@link ChatTitleRequest}: {@link ChatTitleResponse}. */
    public static final String CHAT_TITLE = BASE_PATH + "/chat-title";
    /** POST {@link EmbeddingsRequest}: {@link EmbeddingsResponse}. */
    public static final String EMBEDDINGS = BASE_PATH + "/embeddings";
    /** POST {@link RerankRequest}: {@link RerankResponse}. */
    public static final String RERANK = BASE_PATH + "/rerank";
    /** POST with the audio as the raw request body and its media type in {@code Content-Type}: {@link TranscriptionResponse}. */
    public static final String TRANSCRIPTIONS = BASE_PATH + "/transcriptions";
    /** GET: {@link ModelProfileList}. */
    public static final String MODELS = BASE_PATH + "/models";

    /** Optional query parameter of {@link #TRANSCRIPTIONS}: ISO 639-1 language hint. */
    public static final String PARAM_LANGUAGE = "language";

    private LlmServiceApi() {
    }
}
