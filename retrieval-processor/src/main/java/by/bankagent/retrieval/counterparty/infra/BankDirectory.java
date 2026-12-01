package by.bankagent.retrieval.counterparty.infra;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import by.bankagent.contracts.bankadapter.Counterparty;
import by.bankagent.contracts.bankadapter.Payment;
import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.retrieval.counterparty.CounterpartyEntry;
import by.bankagent.retrieval.counterparty.PaidRecipient;
import org.springframework.stereotype.Component;

/** Reads from {@code bank-adapter} what the counterparty index is built from. */
@Component
public class BankDirectory {

    /** Documents the bank took into work: a draft or a rejected document may carry requisites nobody ever paid to. */
    private static final Set<PaymentStatus> PAID = Set.of(PaymentStatus.ACCEPTED, PaymentStatus.EXECUTED);

    private final BankAdapterClient bankAdapter;

    BankDirectory(BankAdapterClient bankAdapter) {
        this.bankAdapter = bankAdapter;
    }

    /** Entries of the client's counterparty directory. */
    public List<CounterpartyEntry> directory(long clientId) {
        return bankAdapter.counterparties(clientId).items().stream()
                .map(BankDirectory::entry)
                .toList();
    }

    /** Recipients of the payments made since the given date; documents without full recipient requisites are skipped. */
    public List<PaidRecipient> paidRecipients(long clientId, LocalDate since) {
        return bankAdapter.payments(clientId, since.toString()).items().stream()
                .filter(payment -> PAID.contains(payment.status()))
                .filter(BankDirectory::hasRecipient)
                .map(BankDirectory::recipient)
                .toList();
    }

    private static CounterpartyEntry entry(Counterparty counterparty) {
        return new CounterpartyEntry(
                counterparty.counterpartyId(), null, counterparty.name(), counterparty.unp(),
                counterparty.account(), counterparty.bankName(), counterparty.bankBic());
    }

    private static boolean hasRecipient(Payment payment) {
        return isFilled(payment.recipientName()) && isFilled(payment.recipientUnp())
                && isFilled(payment.recipientAccount());
    }

    private static boolean isFilled(String requisite) {
        return requisite != null && !requisite.isBlank();
    }

    private static PaidRecipient recipient(Payment payment) {
        return new PaidRecipient(
                payment.documentId(), payment.recipientName(), payment.recipientUnp(),
                payment.recipientAccount(), payment.recipientBankName(), payment.recipientBankBic());
    }
}
