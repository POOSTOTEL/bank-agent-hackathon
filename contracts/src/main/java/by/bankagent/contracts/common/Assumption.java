package by.bankagent.contracts.common;

import org.jspecify.annotations.Nullable;

/**
 * @param text   what is assumed, for example "rent will be charged again on the 25th"
 * @param basis  why it is assumed: "charged three months in a row"
 * @param caveat how the assumption may turn out wrong: "the amount may differ"
 */
public record Assumption(String text, @Nullable String basis, @Nullable String caveat) {
}
