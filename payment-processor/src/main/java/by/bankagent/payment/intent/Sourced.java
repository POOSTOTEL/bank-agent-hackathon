package by.bankagent.payment.intent;

import by.bankagent.contracts.common.SourceRef;

/** A requisite value together with the place it was taken from. */
public record Sourced<T>(T value, SourceRef source) {
}
