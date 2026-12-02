package by.bankagent.contracts.payment;

/**
 * How much of the matching set the totals cover. {@code bank-adapter} reads every page of the bank's document list,
 * so the set itself is complete; the totals may still leave out documents the service cannot add up.
 *
 * @param complete      every matching document is in the totals: {@code summarized == matched}
 * @param documentsRead documents of the client the bank returned over all pages of its list
 * @param matched       documents that match the filters
 * @param summarized    documents in the totals
 * @param withoutAmount matching documents without an amount or a currency (unfilled drafts); not in the totals
 * @param limit         most documents the service adds up in one request, the newest first; matches beyond it
 *                      are not in the totals
 */
public record PaymentSummaryCoverage(
        boolean complete, int documentsRead, int matched, int summarized, int withoutAmount, int limit) {
}
