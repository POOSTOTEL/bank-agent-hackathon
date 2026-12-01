package by.bankagent.mock.document;

import java.math.BigDecimal;
import java.time.Instant;

import by.bankagent.mock.account.AccountLedger;
import by.bankagent.mock.common.BankMockProperties;
import org.springframework.stereotype.Component;

/**
 * Plays the role of the core banking system: some time after a document is accepted
 * it debits the payer account and marks the document executed, or rejects it.
 */
@Component
class PaymentExecutor {

    private final DocumentStore store;
    private final AccountLedger ledger;
    private final BankCalendar calendar;
    private final BankMockProperties.Execution execution;

    PaymentExecutor(DocumentStore store, AccountLedger ledger, BankCalendar calendar,
                    BankMockProperties properties) {
        this.store = store;
        this.ledger = ledger;
        this.calendar = calendar;
        this.execution = properties.execution();
    }

    void executeDue() {
        Instant now = calendar.now();
        Instant acceptedNoLaterThan = now.minus(execution.delay());
        for (PaymentDocument document : store.findAll()) {
            synchronized (document) {
                if (document.isAwaitingExecutionSince(acceptedNoLaterThan)) {
                    execute(document, now);
                }
            }
        }
    }

    private void execute(PaymentDocument document, Instant now) {
        String account = document.requisite(PaymentAttribute.COMMON_COLUMNS_CUSTOMER_ACCOUNT);
        BigDecimal amount = new BigDecimal(document.requisite(PaymentAttribute.COMMON_COLUMNS_AMOUNT));
        switch (ledger.withdraw(document.clientId(), account, amount)) {
            case DONE -> document.execute(calendar.dateTime(now));
            case INSUFFICIENT_FUNDS -> document.reject("Недостаточно средств на счете " + account);
            case NO_BALANCE -> document.reject("По счету " + account + " нет данных об остатке");
        }
    }
}
