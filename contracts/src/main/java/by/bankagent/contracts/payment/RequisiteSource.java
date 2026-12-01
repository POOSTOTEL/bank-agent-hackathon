package by.bankagent.contracts.payment;

import by.bankagent.contracts.common.SourceRef;

/** Where one requisite of a prepared payment was taken from. */
public record RequisiteSource(RequisiteField field, SourceRef source) {
}
