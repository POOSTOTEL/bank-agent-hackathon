package by.bankagent.payment.intent;

import by.bankagent.contracts.common.SourceRef;
import org.jspecify.annotations.Nullable;

/**
 * One entry of the client's counterparty directory. Entries with the same UNP are accounts of one counterparty.
 */
public record DirectoryEntry(
        String counterpartyId,
        String name,
        String unp,
        String account,
        @Nullable String bankName,
        @Nullable String bankBic) {

    public RecipientRecord toRecipient() {
        return new RecipientRecord(name, unp, account, bankName, bankBic, source());
    }

    public SourceRef source() {
        return SourceRef.counterparty(counterpartyId);
    }
}
