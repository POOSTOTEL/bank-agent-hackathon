package by.bankagent.contracts.common;

/** The seven methods of the bank API; named in data sources and in {@code BANK_API_CALL} audit events. */
public enum BankOperation {
    CLIENT_PROFILE("GET", "/api/v1/clients/{id}"),
    ACCOUNT_BALANCE("GET", "/api/v1/accounts/{accountNumber}/balance"),
    COUNTERPARTIES("GET", "/api/v1/clients/{id}/counterparties"),
    DOCUMENT_LIST("GET", "/api/v1/clients/{id}/documents"),
    DOCUMENT_CREATE("POST", "/api/v1/clients/{id}/documents"),
    DOCUMENT_FILL("PATCH", "/api/v1/clients/{id}/documents/{documentId}"),
    DOCUMENT_SIGN("POST", "/api/v1/clients/{id}/documents/{documentId}/sign");

    private final String httpMethod;
    private final String uriTemplate;

    BankOperation(String httpMethod, String uriTemplate) {
        this.httpMethod = httpMethod;
        this.uriTemplate = uriTemplate;
    }

    public String httpMethod() {
        return httpMethod;
    }

    public String uriTemplate() {
        return uriTemplate;
    }

    /** Human-readable form shown as the source of a fact, for example {@code GET /api/v1/clients/{id}/documents}. */
    public String signature() {
        return httpMethod + " " + uriTemplate;
    }
}
