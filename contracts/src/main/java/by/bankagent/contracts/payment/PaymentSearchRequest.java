package by.bankagent.contracts.payment;

import java.time.LocalDate;
import java.util.List;

import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.common.Money;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.jspecify.annotations.Nullable;

/**
 * Every filter is optional. Defaults applied by the service: statuses {@code EXECUTED} and {@code ACCEPTED},
 * sort {@link PaymentSort#DATE_DESC}, the service's own {@code limit}.
 *
 * @param counterparty    name as the user wrote it, a UNP or an account; resolved through {@code retrieval-processor}
 * @param dateFrom        inclusive
 * @param dateTo          inclusive
 * @param amountFrom      inclusive
 * @param amountTo        inclusive
 * @param purposeContains case-insensitive substring of the payment purpose
 * @param statuses        drafts and rejected documents are returned only when listed here
 */
public record PaymentSearchRequest(
        @Nullable String counterparty,
        @Nullable LocalDate dateFrom,
        @Nullable LocalDate dateTo,
        @Nullable Money amountFrom,
        @Nullable Money amountTo,
        @Nullable String purposeContains,
        @Nullable List<PaymentStatus> statuses,
        @Nullable PaymentSort sort,
        @Nullable @Min(1) @Max(MAX_LIMIT) Integer limit) {

    public static final int MAX_LIMIT = 100;
}
