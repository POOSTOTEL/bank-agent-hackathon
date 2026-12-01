package by.bankagent.bankadapter.payment;

import java.util.Currency;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/** The bank names a currency by its ISO 4217 numeric code, the internal API by the alphabetic one. */
final class CurrencyCodes {

    /** The JDK reports this number for currencies that ISO 4217 gives no numeric code. */
    private static final int NO_NUMERIC_CODE = 0;

    private static final Map<String, String> ALPHABETIC_BY_NUMERIC = Currency.getAvailableCurrencies().stream()
            .filter(currency -> currency.getNumericCode() != NO_NUMERIC_CODE)
            .collect(Collectors.toUnmodifiableMap(
                    Currency::getNumericCodeAsString, Currency::getCurrencyCode, CurrencyCodes::first));

    private CurrencyCodes() {
    }

    /** @return for example {@code BYN} for {@code 933}; empty for a code ISO 4217 does not know */
    static Optional<String> alphabetic(String numericCode) {
        return Optional.ofNullable(ALPHABETIC_BY_NUMERIC.get(numericCode));
    }

    /** Several obsolete currencies share a numeric code; any stable choice will do for them. */
    private static String first(String one, String other) {
        return one.compareTo(other) <= 0 ? one : other;
    }
}
