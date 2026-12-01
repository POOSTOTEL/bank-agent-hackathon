package by.bankagent.contracts.common;

/** Names of the ProblemDetail extension members every Java service returns (architecture, section 7). */
public final class ProblemProperties {

    public static final String CODE = "code";
    public static final String RETRYABLE = "retryable";
    public static final String TRACE_ID = "traceId";
    /** List of {@link FieldViolation}; present for {@code VALIDATION_FAILED}. */
    public static final String VIOLATIONS = "violations";

    private ProblemProperties() {
    }
}
