package by.bankagent.forecast.cashflow;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.jspecify.annotations.Nullable;

/**
 * Documents of the client sorted into what the forecast can use and what it has to report as missing.
 *
 * @param acceptedWithoutAmount ids of accepted documents that carry no amount and cannot be counted
 * @param otherCurrencyCount    documents left out because they are not in the forecast currency
 */
public record PaymentHistory(
        List<ExecutedPayment> executed,
        List<AcceptedDocument> accepted,
        List<Long> acceptedWithoutAmount,
        int otherCurrencyCount) {

    public PaymentHistory {
        executed = List.copyOf(executed);
        accepted = List.copyOf(accepted);
        acceptedWithoutAmount = List.copyOf(acceptedWithoutAmount);
    }

    /**
     * @param currency forecast currency; a document without a currency is taken to be in it
     * @param account  keep only debits from this account; all accounts when null
     */
    public static PaymentHistory of(List<BankDocument> documents, String currency, @Nullable String account) {
        List<ExecutedPayment> executed = new ArrayList<>();
        List<AcceptedDocument> accepted = new ArrayList<>();
        List<Long> acceptedWithoutAmount = new ArrayList<>();
        int otherCurrencyCount = 0;
        for (BankDocument document : documents) {
            if (account != null && !account.equals(document.payerAccount())) {
                continue;
            }
            if (document.currency() != null && !document.currency().equals(currency)) {
                otherCurrencyCount++;
                continue;
            }
            switch (document.state()) {
                case EXECUTED -> executedPayment(document).ifPresent(executed::add);
                case ACCEPTED -> {
                    if (document.amount() == null) {
                        acceptedWithoutAmount.add(document.documentId());
                    } else {
                        accepted.add(acceptedDocument(document, document.amount()));
                    }
                }
            }
        }
        return new PaymentHistory(executed, accepted, acceptedWithoutAmount, otherCurrencyCount);
    }

    public Optional<LocalDate> firstExecutionDate() {
        return executed.stream().map(ExecutedPayment::date).min(LocalDate::compareTo);
    }

    public Optional<LocalDate> lastExecutionDate() {
        return executed.stream().map(ExecutedPayment::date).max(LocalDate::compareTo);
    }

    /** An executed document without an amount or any date cannot take part in a rhythm and is left out. */
    private static Optional<ExecutedPayment> executedPayment(BankDocument document) {
        LocalDate date = document.executionDate() != null ? document.executionDate() : document.documentDate();
        if (date == null || document.amount() == null) {
            return Optional.empty();
        }
        return Optional.of(new ExecutedPayment(
                document.documentId(),
                document.reference(),
                date,
                document.amount(),
                document.payerAccount(),
                document.recipient(),
                document.purpose()));
    }

    private static AcceptedDocument acceptedDocument(BankDocument document, BigDecimal amount) {
        return new AcceptedDocument(
                document.documentId(),
                document.documentDate(),
                amount,
                document.payerAccount(),
                document.recipient(),
                document.purpose());
    }
}
