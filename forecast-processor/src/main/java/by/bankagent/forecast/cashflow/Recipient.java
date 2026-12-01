package by.bankagent.forecast.cashflow;

import java.util.Locale;
import java.util.Optional;

import org.jspecify.annotations.Nullable;

/** Recipient of a payment as the bank returned it; either requisite may be missing. */
public record Recipient(@Nullable String unp, @Nullable String name) {

    private static final String UNP_PREFIX = "unp:";
    private static final String NAME_PREFIX = "name:";

    /** A counterparty is identified by its UNP; the name is used only when the bank returned no UNP. */
    Optional<String> identity() {
        if (unp != null && !unp.isBlank()) {
            return Optional.of(UNP_PREFIX + unp.strip());
        }
        if (name != null && !name.isBlank()) {
            return Optional.of(NAME_PREFIX + name.strip().toLowerCase(Locale.ROOT));
        }
        return Optional.empty();
    }

    boolean isSameCounterparty(Recipient other) {
        Optional<String> identity = identity();
        return identity.isPresent() && identity.equals(other.identity());
    }
}
