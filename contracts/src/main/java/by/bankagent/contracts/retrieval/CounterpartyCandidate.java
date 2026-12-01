package by.bankagent.contracts.retrieval;

import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * A counterparty, identified by its UNP. Exactly one of {@code counterpartyId} and {@code sourceDocumentId}
 * is set: this is the reference a payment is prepared from.
 *
 * @param counterpartyId   id of a directory entry of this counterparty; null when it is known only from payments
 * @param sourceDocumentId latest payment document to this recipient; set when it is absent from the directory
 * @param accounts         all known accounts; more than one means the account has to be chosen
 * @param score            match quality from 0 to 1
 * @param matchedBy        which search stages found the candidate
 */
public record CounterpartyCandidate(
        String name,
        String unp,
        @Nullable String counterpartyId,
        @Nullable Long sourceDocumentId,
        List<CounterpartyAccount> accounts,
        double score,
        List<MatchMethod> matchedBy) {

    public CounterpartyCandidate {
        accounts = List.copyOf(accounts);
        matchedBy = List.copyOf(matchedBy);
    }
}
