package by.bankagent.payment.support;

import java.time.Instant;
import java.time.LocalDate;

import by.bankagent.contracts.bankadapter.Counterparty;
import by.bankagent.contracts.bankadapter.Payment;
import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.common.Money;
import org.jspecify.annotations.Nullable;

/** Builds bank payment documents: an executed payment to ООО Альфа unless told otherwise. */
public final class PaymentFixture {

    private final long documentId;
    private PaymentStatus status = PaymentStatus.EXECUTED;
    private @Nullable LocalDate documentDate = LocalDate.of(2026, 11, 10);
    private @Nullable Money amount = Money.parse("1450.00");
    private @Nullable String currency = "BYN";
    private @Nullable String purpose = "Оплата по договору № 12";
    private @Nullable String payerAccount = Bank.ACCOUNT_MAIN;
    private @Nullable String recipientName = Bank.ALFA.name();
    private @Nullable String recipientUnp = Bank.ALFA.unp();
    private @Nullable String recipientAccount = Bank.ALFA.account();
    private @Nullable String recipientBankName = Bank.ALFA.bankName();
    private @Nullable String recipientBankBic = Bank.ALFA.bankBic();
    private @Nullable String reference;

    private PaymentFixture(long documentId) {
        this.documentId = documentId;
        this.reference = "IFT00000" + documentId;
    }

    public static PaymentFixture payment(long documentId) {
        return new PaymentFixture(documentId);
    }

    /** A draft with nothing filled, as the bank returns it right after creation. */
    public static PaymentFixture emptyDraft(long documentId) {
        PaymentFixture draft = new PaymentFixture(documentId).status(PaymentStatus.DRAFT).on(null).amount(null)
                .purpose(null).payerAccount(null).recipientAccount(null);
        draft.recipientName = null;
        draft.recipientUnp = null;
        draft.recipientBankName = null;
        draft.recipientBankBic = null;
        draft.reference = null;
        return draft;
    }

    public PaymentFixture status(PaymentStatus value) {
        status = value;
        return this;
    }

    public PaymentFixture on(@Nullable LocalDate value) {
        documentDate = value;
        return this;
    }

    public PaymentFixture amount(@Nullable String value) {
        amount = value == null ? null : Money.parse(value);
        return this;
    }

    public PaymentFixture currency(@Nullable String value) {
        currency = value;
        return this;
    }

    public PaymentFixture purpose(@Nullable String value) {
        purpose = value;
        return this;
    }

    public PaymentFixture payerAccount(@Nullable String value) {
        payerAccount = value;
        return this;
    }

    public PaymentFixture to(Counterparty recipient) {
        recipientName = recipient.name();
        recipientUnp = recipient.unp();
        recipientAccount = recipient.account();
        recipientBankName = recipient.bankName();
        recipientBankBic = recipient.bankBic();
        return this;
    }

    public PaymentFixture recipientAccount(@Nullable String value) {
        recipientAccount = value;
        return this;
    }

    public PaymentFixture recipientBankBic(@Nullable String value) {
        recipientBankBic = value;
        return this;
    }

    public PaymentFixture reference(@Nullable String value) {
        reference = value;
        return this;
    }

    public Payment build() {
        return new Payment(documentId, status, null, documentDate, "2026" + documentId % 1000, amount, currency, purpose,
                payerAccount, "791006979", recipientName, recipientUnp, recipientAccount, recipientBankName,
                recipientBankBic, "112", "1", "21", "1", reference, Instant.parse("2026-11-10T13:22:14Z"),
                status == PaymentStatus.EXECUTED ? Instant.parse("2026-11-10T13:25:13Z") : null, false,
                Bank.BANK_USER);
    }
}
