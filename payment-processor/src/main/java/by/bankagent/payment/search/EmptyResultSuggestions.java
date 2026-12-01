package by.bankagent.payment.search;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import by.bankagent.contracts.bankadapter.Payment;
import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.common.Suggestion;
import by.bankagent.contracts.common.SuggestionType;
import by.bankagent.payment.text.UserTexts;
import org.springframework.stereotype.Component;

/**
 * What to offer when a search found nothing. Each suggestion is backed by the client's documents: it
 * is made only when dropping the filter in question does produce matches.
 */
@Component
class EmptyResultSuggestions {

    private static final DateTimeFormatter USER_DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final String TEXT_PREFIX = "suggestion.";
    private static final String STATUS_PREFIX = "status.";

    private final UserTexts texts;

    EmptyResultSuggestions(UserTexts texts) {
        this.texts = texts;
    }

    /**
     * @param criteria       the search that matched nothing
     * @param clientPayments every document of the client
     * @param lookalikes     names of counterparties similar to the one searched for
     */
    List<Suggestion> suggest(SearchCriteria criteria, List<Payment> clientPayments, List<String> lookalikes) {
        List<Suggestion> suggestions = new ArrayList<>();
        if (criteria.hasPeriod()) {
            widerPeriod(criteria, clientPayments).ifPresent(suggestions::add);
        }
        otherStatuses(criteria, clientPayments).ifPresent(suggestions::add);
        if (criteria.hasAmountOrPurpose()) {
            withoutAmountAndPurpose(criteria, clientPayments).ifPresent(suggestions::add);
        }
        lookalikes.forEach(name -> suggestions.add(similarCounterparty(name)));
        return suggestions;
    }

    Suggestion similarCounterparty(String name) {
        return new Suggestion(SuggestionType.SIMILAR_COUNTERPARTY,
                texts.text(TEXT_PREFIX + SuggestionType.SIMILAR_COUNTERPARTY, name), null, null, name);
    }

    /** The counterparty of the request is unknown to the bank and nothing resembles it. */
    Suggestion unknownCounterparty(String query) {
        return new Suggestion(SuggestionType.RELAX_FILTERS,
                texts.text(TEXT_PREFIX + "COUNTERPARTY_UNKNOWN", query), null, null, null);
    }

    private Optional<Suggestion> widerPeriod(SearchCriteria criteria, List<Payment> clientPayments) {
        List<LocalDate> dates = criteria.withoutPeriod().select(clientPayments).stream()
                .map(Payment::documentDate)
                .filter(Objects::nonNull)
                .toList();
        if (dates.isEmpty()) {
            return Optional.empty();
        }
        LocalDate from = Stream.concat(dates.stream(), Stream.ofNullable(criteria.dateFrom()))
                .min(LocalDate::compareTo).orElseThrow();
        LocalDate to = Stream.concat(dates.stream(), Stream.ofNullable(criteria.dateTo()))
                .max(LocalDate::compareTo).orElseThrow();
        String text = texts.text(TEXT_PREFIX + SuggestionType.WIDEN_PERIOD, from.format(USER_DATE),
                to.format(USER_DATE));
        return Optional.of(new Suggestion(SuggestionType.WIDEN_PERIOD, text, from, to, null));
    }

    private Optional<Suggestion> otherStatuses(SearchCriteria criteria, List<Payment> clientPayments) {
        List<PaymentStatus> found = criteria.withAnyStatus().select(clientPayments).stream()
                .map(Payment::status)
                .distinct()
                .sorted()
                .toList();
        if (found.isEmpty()) {
            return Optional.empty();
        }
        String titles = found.stream()
                .map(status -> texts.text(STATUS_PREFIX + status) + " (" + status + ")")
                .collect(Collectors.joining(", "));
        return Optional.of(new Suggestion(SuggestionType.INCLUDE_STATUSES,
                texts.text(TEXT_PREFIX + SuggestionType.INCLUDE_STATUSES, titles), null, null, null));
    }

    private Optional<Suggestion> withoutAmountAndPurpose(
            SearchCriteria criteria, List<Payment> clientPayments) {
        int found = criteria.withoutAmountAndPurpose().select(clientPayments).size();
        if (found == 0) {
            return Optional.empty();
        }
        return Optional.of(new Suggestion(SuggestionType.RELAX_FILTERS,
                texts.text(TEXT_PREFIX + SuggestionType.RELAX_FILTERS, Integer.toString(found)), null, null, null));
    }
}
