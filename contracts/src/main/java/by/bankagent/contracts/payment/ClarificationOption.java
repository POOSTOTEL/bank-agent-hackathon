package by.bankagent.contracts.payment;

import by.bankagent.contracts.common.SourceRef;

/**
 * @param value  the value to send back unchanged in the request field named by the clarification
 * @param source where the bank holds this option: a directory entry, a document or the client profile
 */
public record ClarificationOption(String value, SourceRef source) {
}
