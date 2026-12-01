package by.bankagent.contracts.bankadapter;

import org.jspecify.annotations.Nullable;

/**
 * One entry of the client's counterparty directory: an identifier and an account.
 * Several entries with the same UNP are several accounts of one counterparty.
 */
public record Counterparty(
        String counterpartyId,
        String name,
        String unp,
        String account,
        @Nullable String bankName,
        @Nullable String bankBic) {
}
