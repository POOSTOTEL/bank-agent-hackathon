package by.bankagent.payment.intent;

import org.jspecify.annotations.Nullable;

/**
 * Requisites the user does not see. A repeated payment copies them from its source document;
 * the ones left null are filled by {@code bank-adapter} from its settings.
 */
public record TechnicalRequisites(
        @Nullable String recipientBankCountryCode,
        @Nullable String paymentType,
        @Nullable String paymentUrgency,
        @Nullable String chargesType) {

    public static final TechnicalRequisites ADAPTER_DEFAULTS = new TechnicalRequisites(null, null, null, null);
}
