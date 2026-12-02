package by.bankagent.payment.intent;

import java.util.List;
import java.util.Optional;

import by.bankagent.contracts.common.SourceRef;
import by.bankagent.contracts.payment.ClarificationKind;
import by.bankagent.contracts.payment.ClarificationOption;
import by.bankagent.contracts.payment.PaymentClarification;
import by.bankagent.contracts.payment.PaymentErrorCode;
import by.bankagent.contracts.payment.PaymentProcessorApi;
import by.bankagent.payment.PaymentProcessorErrorCode;
import by.bankagent.platform.error.ApiException;
import org.jspecify.annotations.Nullable;

/**
 * Decides which of the client's own accounts is debited. Only an account of the client's bank profile is accepted.
 * When the user named a currency, only an account in that currency is eligible: the payment is never made in
 * another currency and nothing is converted.
 */
public final class PayerAccountSelection {

    /** Field of the prepare request the chosen account is sent back in. */
    public static final String CHOICE_PARAMETER = "payerAccount";

    private PayerAccountSelection() {
    }

    /**
     * @param client        the client's accounts; their currencies are needed only when {@code currency} is set
     * @param document      source document of a repeated payment; its account is the default when still eligible
     * @param accountChoice account named by the caller
     * @param currency      ISO 4217 code the user asked to pay in; null when none was named
     * @throws ApiException {@code PAYMENT_CURRENCY_UNAVAILABLE} when no account of the client is in {@code currency}
     */
    public static Selection<Sourced<String>> select(
            long clientId, ClientAccounts client, Optional<SourceDocument> document, @Nullable String accountChoice,
            @Nullable String currency) {
        if (client.accounts().isEmpty()) {
            throw new ApiException(PaymentProcessorErrorCode.CLIENT_HAS_NO_ACCOUNTS);
        }
        List<String> eligible = eligibleAccounts(client, currency);
        SourceRef profile = SourceRef.clientProfile(clientId);
        if (accountChoice != null) {
            return eligible.contains(accountChoice)
                    ? chosen(accountChoice, profile)
                    : needsChoice(eligible, profile);
        }
        Optional<Sourced<String>> repeated = document.flatMap(source -> Optional.ofNullable(source.payerAccount())
                .filter(eligible::contains)
                .map(account -> new Sourced<>(account, source.source())));
        if (repeated.isPresent()) {
            return new Selection.Chosen<>(repeated.get());
        }
        if (eligible.size() == 1) {
            return chosen(eligible.getFirst(), profile);
        }
        return needsChoice(eligible, profile);
    }

    /** Fails when the client has no account in the stated currency: no other currency is offered in its place. */
    private static List<String> eligibleAccounts(ClientAccounts client, @Nullable String currency) {
        if (currency == null) {
            return client.accounts();
        }
        List<String> inCurrency = client.accounts().stream()
                .filter(account -> client.currencyOf(account).filter(currency::equals).isPresent())
                .toList();
        if (inCurrency.isEmpty()) {
            // An account whose balance the bank did not return may be the one in this currency: say why it is unknown.
            client.firstUnavailableReason().ifPresent(reason -> {
                throw new ApiException(reason);
            });
            throw currencyUnavailable(currency, client.distinctCurrencies());
        }
        return inCurrency;
    }

    /** The refusal of a payment in a currency the client cannot pay in. */
    static ApiException currencyUnavailable(String currency, List<String> accountCurrencies) {
        String listed = accountCurrencies.isEmpty() ? "-" : String.join(", ", accountCurrencies);
        return new ApiException(PaymentErrorCode.PAYMENT_CURRENCY_UNAVAILABLE, currency, listed)
                .withProperty(PaymentProcessorApi.PROBLEM_CURRENCY, currency)
                .withProperty(PaymentProcessorApi.PROBLEM_ACCOUNT_CURRENCIES, accountCurrencies);
    }

    private static Selection<Sourced<String>> chosen(String account, SourceRef source) {
        return new Selection.Chosen<>(new Sourced<>(account, source));
    }

    private static Selection<Sourced<String>> needsChoice(List<String> accounts, SourceRef profile) {
        return new Selection.NeedsChoice<>(new PaymentClarification(
                ClarificationKind.PAYER_ACCOUNT, CHOICE_PARAMETER,
                accounts.stream().map(account -> new ClarificationOption(account, profile)).toList()));
    }
}
