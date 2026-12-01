package by.bankagent.payment.intent;

import by.bankagent.contracts.bankadapter.PaymentStatus;

/** The draft the bank created for an intent. */
public record BankDraft(long documentId, PaymentStatus status) {
}
