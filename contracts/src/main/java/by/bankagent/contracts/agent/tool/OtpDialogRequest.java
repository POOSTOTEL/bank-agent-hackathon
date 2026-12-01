package by.bankagent.contracts.agent.tool;

/** Data of a successful {@code request_otp_dialog}: the intent the UI is asked to open the OTP dialog for. */
public record OtpDialogRequest(String intentId) {
}
