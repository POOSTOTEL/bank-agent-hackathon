package by.bankagent.payment.intent;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import by.bankagent.contracts.common.ErrorCode;
import org.jspecify.annotations.Nullable;

/**
 * The client's own side of a payment, as its bank profile describes it.
 *
 * @param unp         UNP of the client; a recipient with this UNP is the client itself
 * @param accounts    accounts of the client's bank profile, in the bank's order
 * @param currencies  ISO 4217 code of each account whose balance the bank returned; empty when nobody asked
 * @param unavailable the bank's reason for each account whose balance, and so currency, it did not return
 */
public record ClientAccounts(
        @Nullable String unp, List<String> accounts, Map<String, String> currencies,
        Map<String, ErrorCode> unavailable) {

    public ClientAccounts {
        accounts = List.copyOf(accounts);
        currencies = Map.copyOf(currencies);
        unavailable = Map.copyOf(unavailable);
    }

    public ClientAccounts(@Nullable String unp, List<String> accounts, Map<String, String> currencies) {
        this(unp, accounts, currencies, Map.of());
    }

    public ClientAccounts withCurrencies(Map<String, String> accountCurrencies, Map<String, ErrorCode> unavailableAccounts) {
        return new ClientAccounts(unp, accounts, accountCurrencies, unavailableAccounts);
    }

    public Optional<String> currencyOf(String account) {
        return Optional.ofNullable(currencies.get(account));
    }

    /** The bank's reason why the currency of one of the client's accounts is unknown now, if there is one. */
    public Optional<ErrorCode> firstUnavailableReason() {
        return accounts.stream().map(unavailable::get).filter(Objects::nonNull).findFirst();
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
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .toList();
    }
}
