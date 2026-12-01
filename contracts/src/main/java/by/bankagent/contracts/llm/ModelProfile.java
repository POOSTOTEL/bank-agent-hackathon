package by.bankagent.contracts.llm;

import by.bankagent.contracts.common.Money;
import org.jspecify.annotations.Nullable;

/**
 * A configured model. Keys and base URLs are never part of it.
 *
 * @param id                         profile id used in requests, for example {@code default} or {@code stub}
 * @param model                      model name at the provider
 * @param inputPricePerMillionTokens  price of a million prompt tokens; null when unknown
 * @param outputPricePerMillionTokens price of a million completion tokens; null when unknown
 * @param priceCurrency              ISO 4217 code of the prices
 */
public record ModelProfile(
        String id,
        String model,
        ToolMode toolMode,
        @Nullable Money inputPricePerMillionTokens,
        @Nullable Money outputPricePerMillionTokens,
        @Nullable String priceCurrency) {
}
