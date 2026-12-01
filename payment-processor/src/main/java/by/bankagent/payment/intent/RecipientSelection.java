package by.bankagent.payment.intent;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import by.bankagent.contracts.common.SourceRef;
import by.bankagent.contracts.payment.ClarificationKind;
import by.bankagent.contracts.payment.ClarificationOption;
import by.bankagent.contracts.payment.PaymentClarification;
import by.bankagent.contracts.payment.PaymentErrorCode;
import by.bankagent.platform.error.ApiException;
import org.jspecify.annotations.Nullable;

/**
 * Decides which bank record the recipient's requisites are taken from. The caller's account choice only
 * selects among the accounts the bank returned; a value the bank does not know is answered with the options.
 */
public final class RecipientSelection {

    /** Field of the prepare request the chosen recipient account is sent back in. */
    public static final String CHOICE_PARAMETER = "counterpartyAccountChoice";

    private RecipientSelection() {
    }

    /**
     * Repeats the recipient of a document. The directory is consulted because the counterparty may have
     * changed its account since the document was paid.
     */
    public static Selection<RecipientRecord> fromDocument(
            SourceDocument document, List<DirectoryEntry> directory, @Nullable String accountChoice) {
        RecipientRecord documented = document.recipient();
        List<DirectoryEntry> sameCounterparty = directory.stream()
                .filter(entry -> entry.unp().equals(documented.unp()))
                .toList();
        boolean directoryAgrees = sameCounterparty.isEmpty()
                || sameCounterparty.stream().anyMatch(entry -> entry.account().equals(documented.account()));
        if (accountChoice == null && directoryAgrees) {
            return new Selection.Chosen<>(documented);
        }
        if (accountChoice != null && accountChoice.equals(documented.account())) {
            return new Selection.Chosen<>(documented);
        }
        Optional<DirectoryEntry> chosenEntry = entryWithAccount(sameCounterparty, accountChoice);
        if (chosenEntry.isPresent()) {
            return new Selection.Chosen<>(chosenEntry.get().toRecipient());
        }
        Map<String, SourceRef> options = new LinkedHashMap<>();
        if (documented.account() != null) {
            options.put(documented.account(), document.source());
        }
        sameCounterparty.forEach(entry -> options.putIfAbsent(entry.account(), entry.source()));
        ClarificationKind kind = directoryAgrees
                ? ClarificationKind.COUNTERPARTY_ACCOUNT
                : ClarificationKind.COUNTERPARTY_ACCOUNT_MISMATCH;
        return new Selection.NeedsChoice<>(clarification(kind, options));
    }

    /**
     * Pays a counterparty of the client's directory.
     *
     * @param counterpartyId any directory entry of the counterparty; its other entries are its other accounts
     */
    public static Selection<RecipientRecord> fromDirectory(
            String counterpartyId, List<DirectoryEntry> directory, @Nullable String accountChoice) {
        DirectoryEntry referenced = directory.stream()
                .filter(entry -> entry.counterpartyId().equals(counterpartyId))
                .findFirst()
                .orElseThrow(() -> new ApiException(PaymentErrorCode.COUNTERPARTY_NOT_FOUND));
        List<DirectoryEntry> sameCounterparty = directory.stream()
                .filter(entry -> entry.unp().equals(referenced.unp()))
                .toList();
        Map<String, SourceRef> options = new LinkedHashMap<>();
        sameCounterparty.forEach(entry -> options.putIfAbsent(entry.account(), entry.source()));
        if (accountChoice == null && options.size() == 1) {
            return new Selection.Chosen<>(referenced.toRecipient());
        }
        return entryWithAccount(sameCounterparty, accountChoice)
                .<Selection<RecipientRecord>>map(entry -> new Selection.Chosen<>(entry.toRecipient()))
                .orElseGet(() -> new Selection.NeedsChoice<>(
                        clarification(ClarificationKind.COUNTERPARTY_ACCOUNT, options)));
    }

    private static Optional<DirectoryEntry> entryWithAccount(List<DirectoryEntry> entries, @Nullable String account) {
        return entries.stream().filter(entry -> entry.account().equals(account)).findFirst();
    }

    private static PaymentClarification clarification(ClarificationKind kind, Map<String, SourceRef> options) {
        return new PaymentClarification(kind, CHOICE_PARAMETER, options.entrySet().stream()
                .map(option -> new ClarificationOption(option.getKey(), option.getValue()))
                .toList());
    }
}
