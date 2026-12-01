package by.bankagent.retrieval.counterparty;

import org.jspecify.annotations.Nullable;

/** Recipient requisites of a payment document the bank accepted or executed. */
public record PaidRecipient(
        long documentId,
        String name,
        String unp,
        String account,
        @Nullable String bankName,
        @Nullable String bankBic) {
}
