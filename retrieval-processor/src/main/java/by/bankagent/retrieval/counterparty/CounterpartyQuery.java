package by.bankagent.retrieval.counterparty;

import java.util.Locale;
import java.util.regex.Pattern;

/** What the user identified the counterparty by: a UNP, an account number or a name. */
sealed interface CounterpartyQuery {

    Pattern UNP = Pattern.compile("\\d{9}");
    Pattern ACCOUNT = Pattern.compile("BY\\d{2}[A-Z0-9]{24}");

    record ByUnp(String unp) implements CounterpartyQuery {
    }

    record ByAccount(String account) implements CounterpartyQuery {
    }

    /**
     * @param normalizedName the name in the form of {@link CounterpartyName#normalize}
     */
    record ByName(String normalizedName) implements CounterpartyQuery {
    }

    /** Spaces inside a UNP or an account number are ignored: they are often written in groups of digits. */
    static CounterpartyQuery parse(String query) {
        String compact = query.replaceAll("\\s+", "");
        if (UNP.matcher(compact).matches()) {
            return new ByUnp(compact);
        }
        String upperCase = compact.toUpperCase(Locale.ROOT);
        if (ACCOUNT.matcher(upperCase).matches()) {
            return new ByAccount(upperCase);
        }
        return new ByName(CounterpartyName.normalize(query));
    }
}
