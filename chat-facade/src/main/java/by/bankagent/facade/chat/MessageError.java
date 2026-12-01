package by.bankagent.facade.chat;

/**
 * Why an agent message is a failure.
 *
 * @param message text for the user that says what to do next
 */
public record MessageError(String code, String message, boolean retryable) {
}
