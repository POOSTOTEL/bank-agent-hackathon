package by.bankagent.mock.document;

import java.time.LocalDate;

import by.bankagent.mock.common.ApiException;
import org.jspecify.annotations.Nullable;

record DocumentQuery(
        @Nullable String docType,
        @Nullable Integer statusId,
        @Nullable LocalDate dateFrom,
        @Nullable LocalDate dateTo,
        @Nullable Boolean favorite,
        int limit,
        int offset) {

    static final int MAX_LIMIT = 100;

    DocumentQuery {
        if (limit < 1 || limit > MAX_LIMIT) {
            throw ApiException.badRequest("Параметр limit должен быть в диапазоне от 1 до " + MAX_LIMIT);
        }
        if (offset < 0) {
            throw ApiException.badRequest("Параметр offset не может быть отрицательным");
        }
        if (dateFrom != null && dateTo != null && dateFrom.isAfter(dateTo)) {
            throw ApiException.badRequest("Параметр dateFrom не может быть позже dateTo");
        }
    }

    boolean matches(PaymentDocument document) {
        return (docType == null || document.type().name().equals(docType))
                && (statusId == null || document.status().id() == statusId)
                && (favorite == null || document.isFavorite() == favorite)
                && isWithinDates(document);
    }

    private boolean isWithinDates(PaymentDocument document) {
        if (dateFrom == null && dateTo == null) {
            return true;
        }
        return document.documentDate()
                .filter(date -> dateFrom == null || !date.isBefore(dateFrom))
                .filter(date -> dateTo == null || !date.isAfter(dateTo))
                .isPresent();
    }
}
