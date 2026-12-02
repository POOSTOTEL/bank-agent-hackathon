package by.bankagent.contracts.common;

import org.jspecify.annotations.Nullable;

/**
 * Where a value came from.
 *
 * @param api       bank API method that returned the data ({@link BankOperation#signature()});
 *                  null when the value did not come from the bank
 * @param entityId  account number, counterparty id, document id or client id, depending on {@code type}
 * @param reference bank reference of a payment document (for example {@code IFT0000020095192})
 */
public record SourceRef(SourceType type, @Nullable String api, @Nullable String entityId, @Nullable String reference) {

    public static SourceRef clientProfile(long clientId) {
        return bank(SourceType.CLIENT_PROFILE, BankOperation.CLIENT_PROFILE, Long.toString(clientId), null);
    }

    public static SourceRef accountBalance(String account) {
        return bank(SourceType.ACCOUNT_BALANCE, BankOperation.ACCOUNT_BALANCE, account, null);
    }

    public static SourceRef counterparty(String counterpartyId) {
        return bank(SourceType.COUNTERPARTY_DIRECTORY, BankOperation.COUNTERPARTIES, counterpartyId, null);
    }

    public static SourceRef paymentDocument(long documentId, @Nullable String reference) {
        return bank(SourceType.PAYMENT_DOCUMENT, BankOperation.DOCUMENT_LIST, Long.toString(documentId), reference);
    }

    /** The client's whole list of payment documents, for a value computed over many of them, such as a total. */
    public static SourceRef paymentDocumentList() {
        return new SourceRef(SourceType.PAYMENT_DOCUMENT, BankOperation.DOCUMENT_LIST.signature(), null, null);
    }

    public static SourceRef userRequest() {
        return new SourceRef(SourceType.USER_REQUEST, null, null, null);
    }

    public static SourceRef serviceDefault() {
        return new SourceRef(SourceType.SERVICE_DEFAULT, null, null, null);
    }

    private static SourceRef bank(
            SourceType type, BankOperation operation, String entityId, @Nullable String reference) {
        return new SourceRef(type, operation.signature(), entityId, reference);
    }
}
