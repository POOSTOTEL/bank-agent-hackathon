package by.bankagent.facade.overview;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

import by.bankagent.contracts.bankadapter.BalancesResponse;
import by.bankagent.contracts.bankadapter.Payment;
import by.bankagent.contracts.bankadapter.PaymentStatus;
import by.bankagent.facade.FacadeProperties;
import by.bankagent.facade.FacadeTexts;
import by.bankagent.facade.bank.BankAdapterClient;
import by.bankagent.facade.overview.Overview.Section;
import by.bankagent.facade.overview.Overview.UnavailableSection;
import by.bankagent.platform.error.ApiException;
import by.bankagent.platform.error.ErrorMessages;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Balances and recent payments of a client for the side panel, as far as the bank gives them. */
@Service
public class OverviewService {

    private static final Logger log = LoggerFactory.getLogger(OverviewService.class);

    /** Documents that reached the bank; drafts and documents waiting for a signature are not payments yet. */
    private static final Set<PaymentStatus> SENT_TO_BANK =
            Set.of(PaymentStatus.ACCEPTED, PaymentStatus.EXECUTED, PaymentStatus.REJECTED);

    private static final Comparator<Payment> NEWEST_FIRST = Comparator
            .comparing(Payment::documentDate, Comparator.nullsFirst(Comparator.naturalOrder()))
            .thenComparing(Payment::documentId)
            .reversed();

    private final BankAdapterClient bankAdapter;
    private final ErrorMessages errorMessages;
    private final FacadeProperties properties;
    private final Clock clock;

    public OverviewService(
            BankAdapterClient bankAdapter, ErrorMessages errorMessages, FacadeProperties properties, Clock clock) {
        this.bankAdapter = bankAdapter;
        this.errorMessages = errorMessages;
        this.properties = properties;
        this.clock = clock;
    }

    public Overview of(long clientId) {
        List<UnavailableSection> unavailable = new ArrayList<>();
        Optional<BalancesResponse> balances =
                section(Section.BALANCES, () -> bankAdapter.balances(clientId), unavailable);
        Optional<List<Payment>> payments =
                section(Section.RECENT_PAYMENTS, () -> recentPayments(clientId), unavailable);
        return new Overview(
                balances.map(BalancesResponse::balances).orElse(List.of()),
                balances.map(BalancesResponse::unavailable).orElse(List.of()),
                balances.map(BalancesResponse::totals).orElse(List.of()),
                payments.orElse(List.of()),
                unavailable);
    }

    private List<Payment> recentPayments(long clientId) {
        LocalDate today = LocalDate.now(clock.withZone(properties.bankZone()));
        LocalDate since = today.minus(properties.overview().recentPaymentsPeriod());
        return bankAdapter.paymentsSince(clientId, since).items().stream()
                .filter(payment -> SENT_TO_BANK.contains(payment.status()))
                .sorted(NEWEST_FIRST)
                .limit(properties.overview().recentPaymentsLimit())
                .toList();
    }

    private <T> Optional<T> section(Section section, Supplier<T> read, List<UnavailableSection> unavailable) {
        try {
            return Optional.of(read.get());
        } catch (ApiException failure) {
            log.warn("Overview section {} is unavailable: {}", section, failure.errorCode().code());
            unavailable.add(new UnavailableSection(section, failure.errorCode().code(),
                    errorMessages.detail(failure, FacadeTexts.requestLocale())));
            return Optional.empty();
        }
    }
}
