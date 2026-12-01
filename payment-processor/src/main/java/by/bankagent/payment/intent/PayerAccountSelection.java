package by.bankagent.payment.intent;

import java.util.List;
import java.util.Optional;

import by.bankagent.contracts.common.SourceRef;
import by.bankagent.contracts.payment.ClarificationKind;
import by.bankagent.contracts.payment.ClarificationOption;
import by.bankagent.contracts.payment.PaymentClarification;
import by.bankagent.payment.PaymentProcessorErrorCode;
import by.bankagent.platform.error.ApiException;
import org.jspecify.annotations.Nullable;

/** Decides which of the client's own accounts is debited. Only an account of the client's bank profile is accepted. */
public final class PayerAccountSelection {

    /** Field of the prepare request the chosen account is sent back in. */
    public static final String CHOICE_PARAMETER = "payerAccount";

    private PayerAccountSelection() {
    }

    /**
     * @param clientAccounts accounts of the client's bank profile
     * @param document       source document of a repeated payment; its account is the default when still the client's
     * @param accountChoice  account named by the caller
     */
    public static Selection<Sourced<String>> select(
            long clientId, List<String> clientAccounts, Optional<SourceDocument> document,
            @Nullable String accountChoice) {
        if (clientAccounts.isEmpty()) {
            throw new ApiException(PaymentProcessorErrorCode.CLIENT_HAS_NO_ACCOUNTS);
        }
        SourceRef profile = SourceRef.clientProfile(clientId);
        if (accountChoice != null) {
            return clientAccounts.contains(accountChoice)
                    ? chosen(accountChoice, profile)
                    : needsChoice(clientAccounts, profile);
        }
        Optional<Sourced<String>> repeated = document.flatMap(source -> Optional.ofNullable(source.payerAccount())
                .filter(clientAccounts::contains)
                .map(account -> new Sourced<>(account, source.source())));
        if (repeated.isPresent()) {
            return new Selection.Chosen<>(repeated.get());
        }
        if (clientAccounts.size() == 1) {
            return chosen(clientAccounts.getFirst(), profile);
        }
        return needsChoice(clientAccounts, profile);
    }

    private static Selection<Sourced<String>> chosen(String account, SourceRef source) {
        return new Selection.Chosen<>(new Sourced<>(account, source));
    }

    private static Selection<Sourced<String>> needsChoice(List<String> clientAccounts, SourceRef profile) {
        return new Selection.NeedsChoice<>(new PaymentClarification(
                ClarificationKind.PAYER_ACCOUNT, CHOICE_PARAMETER,
                clientAccounts.stream().map(account -> new ClarificationOption(account, profile)).toList()));
    }
}
