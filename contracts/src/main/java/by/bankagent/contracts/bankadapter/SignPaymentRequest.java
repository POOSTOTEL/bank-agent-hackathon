package by.bankagent.contracts.bankadapter;

import jakarta.validation.constraints.NotBlank;

/**
 * Signs a document with a one-time password. Requires the headers {@code X-Idempotency-Key} and
 * {@code X-User-Id} (the bank user recorded as the signer).
 */
public record SignPaymentRequest(@NotBlank String otp) {

    /** Keeps the one-time password out of logs. */
    @Override
    public String toString() {
        return "SignPaymentRequest[otp=***]";
    }
}
