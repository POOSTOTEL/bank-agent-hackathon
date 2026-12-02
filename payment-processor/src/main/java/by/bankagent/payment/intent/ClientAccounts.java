package by.bankagent.payment.intent;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.jspecify.annotations.Nullable;

/**
 * The client's own side of a payment, as its bank profile describes it.
 *
 * @param unp        UNP of the client; a recipient with this UNP is the client itself
 * @param accounts   accounts of the client's bank profile, in the bank's order
 * @param currencies ISO 4217 code of each account whose balance the bank returned; empty when nobody asked
 */
public record ClientAccounts(@Nullable String unp, List<String> accounts, Map<String, String> currencies) {

    public ClientAccounts {
        accounts = List.copyOf(accounts);
        currencies = Map.copyOf(currencies);
    }

    public ClientAccounts withCurrencies(Map<String, String> accountCurrencies) {
        return new ClientAccounts(unp, accounts, accountCurrencies);
    }

    public Optional<String> currencyOf(String account) {
        return Optional.ofNullable(currencies.get(account));
    }

    /** The recipient is the client: its UNP is the client's, or its account is one of the client's accounts. */
    public boolean isOwn(@Nullable String recipientUnp, @Nullable String recipientAccount) {
        boolean ownUnp = unp != null && !unp.isBlank() && unp.equals(recipientUnp);
        return ownUnp || recipientAccount != null && accounts.contains(recipientAccount);
    }

    /** Currencies of the client's accounts, sorted and without repeats. */
    public List<String> distinctCurrencies() {
        return accounts.stream()
                .map(currencies::get)
                .filter(currency -> currency != null)
                .distinct()
                .sorted()
                .toList();
    }
}
