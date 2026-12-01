package by.bankagent.platform.error;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import by.bankagent.contracts.common.ErrorCode;
import org.jspecify.annotations.Nullable;

/**
 * The only exception a service throws to answer with an error. The common handler turns it into a
 * ProblemDetail with the localized text of {@code error.<code>}; the REST client factory raises it
 * for a ProblemDetail received from another service, keeping that service's code, status and text.
 */
public class ApiException extends RuntimeException {

    private final ErrorCode errorCode;
    private final transient Object[] messageArguments;
    private final @Nullable String remoteDetail;
    private final transient Map<String, Object> properties = new LinkedHashMap<>();

    /**
     * @param messageArguments values for the {@code {0}}, {@code {1}} placeholders of the message text
     */
    public ApiException(ErrorCode errorCode, Object... messageArguments) {
        this(errorCode, messageArguments, null, null);
    }

    public ApiException(ErrorCode errorCode, Throwable cause, Object... messageArguments) {
        this(errorCode, messageArguments, null, cause);
    }

    private ApiException(
            ErrorCode errorCode, Object[] messageArguments, @Nullable String remoteDetail, @Nullable Throwable cause) {
        super(remoteDetail == null ? errorCode.code() : errorCode.code() + ": " + remoteDetail, cause);
        this.errorCode = errorCode;
        this.messageArguments = messageArguments.clone();
        this.remoteDetail = remoteDetail;
    }

    /**
     * An error reported by another service. Its text is already localized for the caller's language
     * and is passed on unchanged.
     */
    public static ApiException remote(ErrorCode errorCode, String detail, Map<String, Object> properties) {
        ApiException exception = new ApiException(errorCode, new Object[0], detail, null);
        exception.properties.putAll(properties);
        return exception;
    }

    /** Adds an extension member of the ProblemDetail, for example {@code clarifications}. */
    public ApiException withProperty(String name, Object value) {
        properties.put(name, value);
        return this;
    }

    public ErrorCode errorCode() {
        return errorCode;
    }

    /** Compares by code, so a code received from another service equals the enum constant of the contract. */
    public boolean hasCode(ErrorCode other) {
        return errorCode.code().equals(other.code());
    }

    public Object[] messageArguments() {
        return messageArguments.clone();
    }

    /** Text received from the service that raised the error; null for an error raised locally. */
    public @Nullable String remoteDetail() {
        return remoteDetail;
    }

    /** Extension members of the ProblemDetail; for a remote error they are plain maps and lists as parsed from JSON. */
    public Map<String, Object> properties() {
        return Collections.unmodifiableMap(properties);
    }
}
