package by.bankagent.contracts.agent;

public enum UiActionType {
    /** Show the payment card with the "Confirm" and "Cancel" buttons. */
    SHOW_PAYMENT_CONFIRMATION,
    /** Open the OTP dialog for the pending payment: the user said "yes" in the chat. */
    OPEN_OTP_DIALOG
}
