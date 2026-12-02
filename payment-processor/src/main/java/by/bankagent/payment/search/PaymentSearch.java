package by.bankagent.payment.search;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import by.bankagent.contracts.bankadapter.Payment;
import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.contracts.common.FieldViolation;
import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.common.ProblemProperties;
import by.bankagent.contracts.common.SourceRef;
import by.bankagent.contracts.common.Suggestion;
import by.bankagent.contracts.payment.PaymentErrorCode;
import by.bankagent.contracts.payment.PaymentProcessorApi;
import by.bankagent.contracts.payment.PaymentSearchRequest;
import by.bankagent.contracts.payment.PaymentSearchResponse;
import by.bankagent.contracts.payment.PaymentSort;
import by.bankagent.contracts.payment.PaymentSummaryCoverage;
import by.bankagent.contracts.payment.PaymentSummaryFilters;
import by.bankagent.contracts.payment.PaymentSummaryRequest;
import by.bankagent.contracts.payment.PaymentSummaryResponse;
import by.bankagent.contracts.retrieval.CounterpartyCandidate;
import by.bankagent.contracts.retrieval.ResolveCounterpartyRequest;
import by.bankagent.contracts.retrieval.ResolveCounterpartyResponse;
import by.bankagent.payment.search.infra.CounterpartyResolutionClient;
import by.bankagent.payment.search.infra.PaymentHistoryClient;
import by.bankagent.payment.text.UserTexts;
import by.bankagent.platform.error.ApiException;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

/**
 * Finds payment documents of a client. The bank cannot filter by counterparty, so all documents are
 * read through {@code bank-adapter} and filtered here; a counterparty named in free text is resolved
 * to a UNP by {@code retrieval-processor} first. The same filters give totals over the whole matching set.
 */
@Service
public class PaymentSearch {

    private static final List<PaymentStatus> DEFAULT_STATUSES = List.of(PaymentStatus.EXECUTED, PaymentStatus.ACCEPTED);
    /** "How much have I paid" counts what has actually left the account. */
    private static final List<PaymentStatus> DEFAULT_SUMMARY_STATUSES = List.of(PaymentStatus.EXECUTED);
    private static final PaymentSort DEFAULT_SORT = PaymentSort.DATE_DESC;

    private final PaymentHistoryClient history;
    private final CounterpartyResolutionClient counterparties;
    private final EmptyResultSuggestions suggestions;
    private final SearchProperties properties;
    private final UserTexts texts;

    PaymentSearch(
            PaymentHistoryClient history, CounterpartyResolutionClient counterparties,
            EmptyResultSuggestions suggestions, SearchProperties properties, UserTexts texts) {
        this.history = history;
        this.counterparties = counterparties;
        this.suggestions = suggestions;
        this.properties = properties;
        this.texts = texts;
    }

    public PaymentSearchResponse search(long clientId, PaymentSearchRequest request) {
        requireOrderedBounds(request.dateFrom(), request.dateTo(), request.amountFrom(), request.amountTo());
        String counterpartyQuery = blankToNull(request.counterparty());
        if (counterpartyQuery == null) {
            return search(clientId, criteria(request, null), List.of());
        }
        ResolveCounterpartyResponse resolution = resolve(clientId, counterpartyQuery);
        if (resolution.candidates().isEmpty()) {
            return nothingForUnknownCounterparty(counterpartyQuery, criteria(request, null), resolution);
        }
        CounterpartyCandidate matched = singleCounterparty(resolution);
        return search(clientId, criteria(request, matched), lookalikes(resolution, matched));
    }

    /**
     * Count, sum and average per currency over every payment matching the filters, not over one page of them.
     * Without statuses only executed payments are counted.
     */
    public PaymentSummaryResponse summarize(long clientId, PaymentSummaryRequest request) {
        requireOrderedBounds(request.dateFrom(), request.dateTo(), request.amountFrom(), request.amountTo());
        String counterpartyQuery = blankToNull(request.counterparty());
        if (counterpartyQuery == null) {
            return summarize(clientId, summaryCriteria(request, null), List.of());
        }
        ResolveCounterpartyResponse resolution = resolve(clientId, counterpartyQuery);
        if (resolution.candidates().isEmpty()) {
            SearchCriteria criteria = summaryCriteria(request, null);
            return new PaymentSummaryResponse(List.of(), toSummaryFilters(criteria),
                    new PaymentSummaryCoverage(true, 0, 0, 0, 0, criteria.limit()), List.of(),
                    unknownCounterpartySuggestions(counterpartyQuery, resolution));
        }
        CounterpartyCandidate matched = singleCounterparty(resolution);
        return summarize(clientId, summaryCriteria(request, matched), lookalikes(resolution, matched));
    }

    private PaymentSummaryResponse summarize(long clientId, SearchCriteria criteria, List<String> lookalikes) {
        List<Payment> clientPayments = history.payments(clientId).items();
        PaymentTotals totals = PaymentTotals.of(criteria, clientPayments);
        List<Suggestion> offered = totals.coverage().matched() == 0
                ? suggestions.suggest(criteria, clientPayments, lookalikes)
                : List.of();
        return new PaymentSummaryResponse(totals.currencies(), toSummaryFilters(criteria), totals.coverage(),
                List.of(SourceRef.paymentDocumentList()), offered);
    }

    private static PaymentSummaryFilters toSummaryFilters(SearchCriteria criteria) {
        return new PaymentSummaryFilters(criteria.counterpartyUnp(), criteria.counterpartyName(), criteria.dateFrom(),
                criteria.dateTo(), criteria.amountFrom(), criteria.amountTo(), criteria.purposeContains(),
                criteria.statuses());
    }

    private ResolveCounterpartyResponse resolve(long clientId, String counterpartyQuery) {
        return counterparties.resolve(clientId, new ResolveCounterpartyRequest(counterpartyQuery, null));
    }

    private PaymentSearchResponse search(long clientId, SearchCriteria criteria, List<String> lookalikes) {
        List<Payment> clientPayments = history.payments(clientId).items();
        List<Payment> matched = criteria.select(clientPayments);
        List<Payment> returned = matched.stream().limit(criteria.limit()).toList();
        List<Suggestion> offered = matched.isEmpty()
                ? suggestions.suggest(criteria, clientPayments, lookalikes)
                : List.of();
        return new PaymentSearchResponse(returned, matched.size(), criteria.toAppliedFilters(),
                returned.stream()
                        .map(payment -> SourceRef.paymentDocument(payment.documentId(), payment.reference()))
                        .toList(),
                offered);
    }

    private PaymentSearchResponse nothingForUnknownCounterparty(
            String query, SearchCriteria criteria, ResolveCounterpartyResponse resolution) {
        return new PaymentSearchResponse(List.of(), 0, criteria.toAppliedFilters(), List.of(),
                unknownCounterpartySuggestions(query, resolution));
    }

    private List<Suggestion> unknownCounterpartySuggestions(String query, ResolveCounterpartyResponse resolution) {
        return resolution.similar().isEmpty()
                ? List.of(suggestions.unknownCounterparty(query))
                : lookalikes(resolution, null).stream().map(suggestions::similarCounterparty).toList();
    }

    /**
     * The best candidate, unless another counterparty matches about as well. The resolver also reports
     * ambiguity when the best candidate merely has several accounts, which does not matter for a search by UNP.
     */
    private static CounterpartyCandidate singleCounterparty(ResolveCounterpartyResponse resolution) {
        CounterpartyCandidate best = resolution.candidates().getFirst();
        boolean severalCounterparties = resolution.candidates().stream()
                .map(CounterpartyCandidate::unp)
                .distinct()
                .count() > 1;
        if (resolution.ambiguous() && severalCounterparties && best.accounts().size() <= 1) {
            throw new ApiException(PaymentErrorCode.COUNTERPARTY_AMBIGUOUS)
                    .withProperty(PaymentProcessorApi.PROBLEM_CANDIDATES, resolution.candidates());
        }
        return best;
    }

    private List<String> lookalikes(ResolveCounterpartyResponse resolution, @Nullable CounterpartyCandidate matched) {
        return Stream.concat(resolution.candidates().stream(), resolution.similar().stream())
                .filter(candidate -> matched == null || !candidate.unp().equals(matched.unp()))
                .map(CounterpartyCandidate::name)
                .distinct()
                .limit(properties.lookalikeSuggestions())
                .toList();
    }

    private SearchCriteria criteria(PaymentSearchRequest request, @Nullable CounterpartyCandidate counterparty) {
        List<PaymentStatus> statuses = request.statuses() == null || request.statuses().isEmpty()
                ? DEFAULT_STATUSES
                : request.statuses().stream().distinct().toList();
        return new SearchCriteria(
                counterparty == null ? null : counterparty.unp(),
                counterparty == null ? null : counterparty.name(),
                request.dateFrom(),
                request.dateTo(),
                request.amountFrom(),
                request.amountTo(),
                blankToNull(request.purposeContains()),
                statuses,
                Objects.requireNonNullElse(request.sort(), DEFAULT_SORT),
                Objects.requireNonNullElse(request.limit(), properties.defaultLimit()));
    }

    /** The summary is never cut to a page: its limit is the most documents the service adds up at once. */
    private SearchCriteria summaryCriteria(
            PaymentSummaryRequest request, @Nullable CounterpartyCandidate counterparty) {
        List<PaymentStatus> statuses = request.statuses() == null || request.statuses().isEmpty()
                ? DEFAULT_SUMMARY_STATUSES
                : request.statuses().stream().distinct().toList();
        return new SearchCriteria(
                counterparty == null ? null : counterparty.unp(),
                counterparty == null ? null : counterparty.name(),
                request.dateFrom(),
                request.dateTo(),
                request.amountFrom(),
                request.amountTo(),
                blankToNull(request.purposeContains()),
                statuses,
                DEFAULT_SORT,
                properties.summaryLimit());
    }

    private void requireOrderedBounds(
            @Nullable LocalDate dateFrom, @Nullable LocalDate dateTo,
            @Nullable Money amountFrom, @Nullable Money amountTo) {
        if (dateFrom != null && dateTo != null && dateFrom.isAfter(dateTo)) {
            throw invalid("dateTo", "violation.dateRange");
        }
        if (amountFrom != null && amountTo != null && amountFrom.amount().compareTo(amountTo.amount()) > 0) {
            throw invalid("amountTo", "violation.amountRange");
        }
    }

    private ApiException invalid(String field, String textKey) {
        return new ApiException(CommonErrorCode.VALIDATION_FAILED)
                .withProperty(ProblemProperties.VIOLATIONS, List.of(new FieldViolation(field, texts.text(textKey))));
    }

    private static @Nullable String blankToNull(@Nullable String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
