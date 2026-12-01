package by.bankagent.contracts.common;

/**
 * @param field   path of the request field, for example {@code plannedPayments[0].amount}
 * @param message localized reason
 */
public record FieldViolation(String field, String message) {
}
