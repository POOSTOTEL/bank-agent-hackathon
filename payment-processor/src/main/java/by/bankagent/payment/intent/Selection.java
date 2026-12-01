package by.bankagent.payment.intent;

import by.bankagent.contracts.payment.PaymentClarification;

/** Outcome of picking one value among the options the bank holds: the value, or the choice the user has to make. */
public sealed interface Selection<T> {

    record Chosen<T>(T value) implements Selection<T> {
    }

    record NeedsChoice<T>(PaymentClarification clarification) implements Selection<T> {
    }
}
