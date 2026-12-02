package by.bankagent.contracts.agent.tool;

import java.time.LocalDate;
import java.util.List;

import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.common.Money;
import org.jspecify.annotations.Nullable;

/**
 * Arguments of {@code summarize_payments}; the same filters as {@code PaymentSummaryRequest}, all optional.
 *
 * @param counterparty    name as the user wrote it, or a UNP
 * @param dateFrom        inclusive
 * @param dateTo          inclusive
 * @param purposeContains substring of the payment purpose
 * @param statuses        only executed payments are counted when null
 */
public record SummarizePaymentsParams(
        @Nullable String counterparty,
        @Nullable LocalDate dateFrom,
        @Nullable LocalDate dateTo,
        @Nullable Money amountFrom,
        @Nullable Money amountTo,
        @Nullable String purposeContains,
        @Nullable List<PaymentStatus> statuses) {
}
