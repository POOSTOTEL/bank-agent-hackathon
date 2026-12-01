package by.bankagent.contracts.common;

/**
 * Error codes shared by all Java services. The {@code BANK_*} and {@code *_NOT_FOUND} group is what
 * {@code bank-adapter} maps both bank error formats to; texts live in {@code platform-messages_*.properties}.
 */
public enum CommonErrorCode implements ErrorCode {
    MALFORMED_REQUEST(400, false),
    UNAUTHORIZED(401, false),
    ACCESS_DENIED(403, false),
    NOT_FOUND(404, false),
    METHOD_NOT_ALLOWED(405, false),
    VALIDATION_FAILED(422, false),
    INTERNAL_ERROR(500, false),
    /** One of our own services did not answer or answered with something that is not a ProblemDetail. */
    DEPENDENCY_UNAVAILABLE(503, true),
    DEPENDENCY_TIMEOUT(504, true),

    BANK_UNAVAILABLE(502, true),
    BANK_TIMEOUT(504, true),
    /** The bank refused our request as malformed or unauthorized: a defect on our side, repeating will not help. */
    BANK_REJECTED_REQUEST(502, false),
    CLIENT_NOT_FOUND(404, false),
    ACCOUNT_NOT_FOUND(404, false),
    DOCUMENT_NOT_FOUND(404, false),
    DOCUMENT_STATE_CONFLICT(409, false),
    REQUISITE_INVALID(422, false),
    SIGNATURE_REJECTED(422, false);

    private final int httpStatus;
    private final boolean retryable;

    CommonErrorCode(int httpStatus, boolean retryable) {
        this.httpStatus = httpStatus;
        this.retryable = retryable;
    }

    @Override
    public String code() {
        return name();
    }

    @Override
    public int httpStatus() {
        return httpStatus;
    }

    @Override
    public boolean retryable() {
        return retryable;
    }
}
