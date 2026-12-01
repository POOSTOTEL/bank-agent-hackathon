package by.bankagent.contracts.payment;

import jakarta.validation.constraints.NotBlank;

/**
 * @param otp            one-time password entered by the user
 * @param requisitesHash hash of the requisites the UI showed; must equal {@link PaymentIntent#requisitesHash()}
 */
public record ConfirmPaymentRequest(@NotBlank String otp, @NotBlank String requisitesHash) {

    /** Keeps the one-time password out of logs. */
    @Override
    public String toString() {
        return "ConfirmPaymentRequest[otp=***, requisitesHash=" + requisitesHash + "]";
    }
}
