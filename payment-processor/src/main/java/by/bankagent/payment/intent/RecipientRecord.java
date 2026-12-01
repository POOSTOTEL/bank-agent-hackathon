package by.bankagent.payment.intent;

import java.util.ArrayList;
import java.util.List;

import by.bankagent.contracts.bankadapter.PaymentRecipient;
import by.bankagent.contracts.common.SourceRef;
import by.bankagent.contracts.payment.RequisiteField;
import by.bankagent.contracts.payment.RequisiteSource;
import org.jspecify.annotations.Nullable;

/**
 * Requisites of a recipient exactly as one bank record holds them: a payment document or a directory
 * entry. Any of them may be unfilled, for example in a draft.
 */
public record RecipientRecord(
        @Nullable String name,
        @Nullable String unp,
        @Nullable String account,
        @Nullable String bankName,
        @Nullable String bankBic,
        SourceRef source) {

    public List<RequisiteField> missingFields() {
        List<RequisiteField> missing = new ArrayList<>();
        addIfBlank(missing, RequisiteField.RECIPIENT_NAME, name);
        addIfBlank(missing, RequisiteField.RECIPIENT_UNP, unp);
        addIfBlank(missing, RequisiteField.RECIPIENT_ACCOUNT, account);
        addIfBlank(missing, RequisiteField.RECIPIENT_BANK_NAME, bankName);
        addIfBlank(missing, RequisiteField.RECIPIENT_BANK_BIC, bankBic);
        return missing;
    }

    public PaymentRecipient toPaymentRecipient() {
        if (name == null || unp == null || account == null || bankName == null || bankBic == null) {
            throw new IllegalStateException("Recipient record is incomplete: " + missingFields());
        }
        return new PaymentRecipient(name, unp, account, bankName, bankBic);
    }

    public List<RequisiteSource> requisiteSources() {
        return List.of(
                new RequisiteSource(RequisiteField.RECIPIENT_NAME, source),
                new RequisiteSource(RequisiteField.RECIPIENT_UNP, source),
                new RequisiteSource(RequisiteField.RECIPIENT_ACCOUNT, source),
                new RequisiteSource(RequisiteField.RECIPIENT_BANK_NAME, source),
                new RequisiteSource(RequisiteField.RECIPIENT_BANK_BIC, source));
    }

    private static void addIfBlank(List<RequisiteField> missing, RequisiteField field, @Nullable String value) {
        if (value == null || value.isBlank()) {
            missing.add(field);
        }
    }
}
