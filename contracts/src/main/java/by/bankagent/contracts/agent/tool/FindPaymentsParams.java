package by.bankagent.contracts.agent.tool;

import java.time.LocalDate;
import java.util.List;

import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.payment.PaymentSearchRequest;
import by.bankagent.contracts.payment.PaymentSort;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.jspecify.annotations.Nullable;

/**
 * Arguments of {@code find_payments}; the same filters as {@code PaymentSearchRequest}, all optional.
 *
 * @param counterparty    name as the user wrote it, or a UNP
 * @param dateFrom        inclusive
 * @param dateTo          inclusive
 * @param purposeContains substring of the payment purpose
 * @param statuses        executed and accepted payments are searched when null
 */
public record FindPaymentsParams(
        @Nullable String counterparty,
        @Nullable LocalDate dateFrom,
        @Nullable LocalDate dateTo,
        @Nullable Money amountFrom,
        @Nullable Money amountTo,
        @Nullable String purposeContains,
        @Nullable List<PaymentStatus> statuses,
        @Nullable PaymentSort sort,
        @Nullable @Min(1) @Max(PaymentSearchRequest.MAX_LIMIT) Integer limit) {
}
