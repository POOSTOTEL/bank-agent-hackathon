package by.bankagent.contracts.agent.tool;

/**
 * {@code request_otp_dialog} takes no arguments: it asks the UI to open the OTP dialog for the intent
 * awaiting confirmation in this chat. It signs nothing; the signature is sent only from that dialog.
 */
public record RequestOtpDialogParams() {
}
