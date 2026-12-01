package by.bankagent.retrieval.counterparty;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Decides what goes into the index of a client: the directory, plus recipients known only from payments. */
final class IndexContent {

    private IndexContent() {
    }

    /**
     * An account is indexed once. The directory wins over the payment history; of several payments to
     * an account missing from the directory the latest one is kept: document ids grow in the order
     * the bank receives the documents.
     */
    static List<CounterpartyEntry> of(List<CounterpartyEntry> directory, List<PaidRecipient> paidRecipients) {
        Map<AccountKey, CounterpartyEntry> entries = new LinkedHashMap<>();
        for (CounterpartyEntry entry : directory) {
            entries.putIfAbsent(new AccountKey(entry.unp(), entry.account()), entry);
        }
        Map<AccountKey, PaidRecipient> latestPayments = new LinkedHashMap<>();
        for (PaidRecipient recipient : paidRecipients) {
            AccountKey key = new AccountKey(recipient.unp(), recipient.account());
            if (!entries.containsKey(key)) {
                latestPayments.merge(key, recipient, IndexContent::later);
            }
        }
        List<CounterpartyEntry> content = new ArrayList<>(entries.values());
        latestPayments.values().forEach(recipient -> content.add(new CounterpartyEntry(
                null, recipient.documentId(), recipient.name(), recipient.unp(), recipient.account(),
                recipient.bankName(), recipient.bankBic())));
        return content;
    }

    private static PaidRecipient later(PaidRecipient first, PaidRecipient second) {
        return second.documentId() > first.documentId() ? second : first;
    }

    private record AccountKey(String unp, String account) {
    }
}
