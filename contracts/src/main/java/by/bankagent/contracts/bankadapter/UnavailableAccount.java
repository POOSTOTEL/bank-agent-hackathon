package by.bankagent.contracts.bankadapter;

import by.bankagent.contracts.common.CommonErrorCode;

/**
 * An account whose balance the bank did not return.
 *
 * @param reason  why the balance is missing, for example {@code BANK_TIMEOUT} or {@code ACCOUNT_NOT_FOUND}
 * @param message localized text of the reason
 */
public record UnavailableAccount(String account, CommonErrorCode reason, String message) {
}
