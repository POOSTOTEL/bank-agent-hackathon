package by.bankagent.contracts.payment;

import java.time.LocalDate;
import java.util.List;

import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.common.Money;
import org.jspecify.annotations.Nullable;

/**
 * Totals over every payment document that matches the filters; the filters are those of {@link PaymentSearchRequest}
 * without order and limit. The bank keeps only the client's own payment orders, so every document is outgoing.
 * Default applied by the service: status {@code EXECUTED} only, so the totals say how much has actually been paid;
 * accepted, rejected and unsigned documents are counted only when listed in {@code statuses}.
 *
 * @param counterparty    name as the user wrote it, a UNP or an account; resolved through {@code retrieval-processor}
 * @param dateFrom        inclusive
 * @param dateTo          inclusive
 * @param amountFrom      inclusive
 * @param amountTo        inclusive
 * @param purposeContains case-insensitive substring of the payment purpose
 */
public record PaymentSummaryRequest(
        @Nullable String counterparty,
        @Nullable LocalDate dateFrom,
        @Nullable LocalDate dateTo,
        @Nullable Money amountFrom,
        @Nullable Money amountTo,
        @Nullable String purposeContains,
        @Nullable List<PaymentStatus> statuses) {
}
