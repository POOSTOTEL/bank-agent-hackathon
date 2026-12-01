package by.bankagent.contracts.common;

import org.jspecify.annotations.Nullable;

/**
 * @param text   what is missing in the data, for example "the bank does not return incoming payments"
 * @param impact how it affects the conclusion: "inflows are not included in the forecast"
 */
public record DataGap(String text, @Nullable String impact) {
}
