package by.bankagent.contracts.payment;

import by.bankagent.contracts.common.Money;
import org.jspecify.annotations.Nullable;

/**
 * A condition that does not block the intent but must be shown to the user.
 *
 * @param message   localized text
 * @param available balance of the account to debit, for {@link PaymentWarningCode#INSUFFICIENT_FUNDS}
 * @param required  amount of the payment
 * @param shortfall {@code required - available}
 */
public record PaymentWarning(
        PaymentWarningCode code,
        String message,
        @Nullable Money available,
        @Nullable Money required,
        @Nullable Money shortfall) {
}
