package by.bankagent.retrieval.counterparty;

import org.jspecify.annotations.Nullable;

/**
 * One account of a counterparty in the index. Exactly one of {@code counterpartyId} and
 * {@code sourceDocumentId} is set.
 *
 * @param counterpartyId   id of the directory entry that holds the account
 * @param sourceDocumentId latest payment to this account, for a recipient absent from the directory
 */
public record CounterpartyEntry(
        @Nullable String counterpartyId,
        @Nullable Long sourceDocumentId,
        String name,
        String unp,
        String account,
        @Nullable String bankName,
        @Nullable String bankBic) {

    public String normalizedName() {
        return CounterpartyName.normalize(name);
    }
}
