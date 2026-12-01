package by.bankagent.forecast.cashflow;

import by.bankagent.contracts.common.CommonErrorCode;

/**
 * An account whose balance the bank did not return.
 *
 * @param message localized text of the reason, as received from {@code bank-adapter}
 */
public record UnavailableFunds(String account, CommonErrorCode reason, String message) {
}
