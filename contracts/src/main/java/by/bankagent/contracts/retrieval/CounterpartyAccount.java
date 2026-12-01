package by.bankagent.contracts.retrieval;

import org.jspecify.annotations.Nullable;

/**
 * @param counterpartyId directory entry that holds this account; null for an account seen only in payments
 */
public record CounterpartyAccount(
        String account,
        @Nullable String counterpartyId,
        @Nullable String bankName,
        @Nullable String bankBic) {
}
