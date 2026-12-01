package by.bankagent.contracts.common;

/**
 * Stable error code of the ProblemDetail contract. The localized text is looked up by the key
 * {@code error.<code>} in the message bundles of the service that raises the error.
 */
public interface ErrorCode {

    String code();

    int httpStatus();

    /** Whether repeating the same request later may succeed; reported to the caller as {@code retryable}. */
    boolean retryable();
}
