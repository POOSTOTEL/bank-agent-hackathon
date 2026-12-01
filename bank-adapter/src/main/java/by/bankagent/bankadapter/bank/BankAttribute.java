package by.bankagent.bankadapter.bank;

import org.jspecify.annotations.Nullable;

/**
 * One requisite of a document.
 *
 * @param value null or an empty string means the requisite is not filled
 */
public record BankAttribute(String enumName, @Nullable String value) {
}
