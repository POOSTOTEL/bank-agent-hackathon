package by.bankagent.contracts.retrieval;

/** Paths of the internal API of {@code retrieval-processor}. */
public final class RetrievalProcessorApi {

    public static final String BASE_PATH = "/internal/v1";

    /** POST {@link NormalizeTextRequest}: {@link NormalizeTextResponse}. */
    public static final String NORMALIZE_TEXT = BASE_PATH + "/text/normalize";
    /** POST {@link ResolveCounterpartyRequest}: {@link ResolveCounterpartyResponse}. */
    public static final String RESOLVE_COUNTERPARTIES = BASE_PATH + "/clients/{clientId}/counterparties/resolve";
    /** POST without a body: {@link RefreshIndexResponse}. */
    public static final String REFRESH_INDEX = BASE_PATH + "/clients/{clientId}/index/refresh";
    /** GET: {@link GlossaryTermList}; PUT {@link GlossaryTermList} adds or replaces terms and returns the stored ones. */
    public static final String GLOSSARY_TERMS = BASE_PATH + "/glossary/terms";

    private RetrievalProcessorApi() {
    }
}
