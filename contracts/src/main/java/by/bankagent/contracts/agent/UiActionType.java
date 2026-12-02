package by.bankagent.contracts.agent;

public enum UiActionType {
    /** Show the payment card with the "Confirm" and "Cancel" buttons. */
    SHOW_PAYMENT_CONFIRMATION,
    /** Open the OTP dialog for the pending payment: the user said "yes" in the chat. */
    OPEN_OTP_DIALOG,
    /**
     * The intent changed its state in this turn: it was cancelled from the chat, found expired, or replaced
     * by a newer draft. The UI must apply the given intent's new state to every payment card and OTP dialog
     * with the same {@code intentId}, wherever in the chat history they are: a card of a final intent loses its
     * buttons and timer and shows the new status, an open OTP dialog of it is closed. The action carries the
     * intent as {@code payment-processor} returned it after the change.
     */
    UPDATE_PAYMENT_STATUS
}
