package by.bankagent.forecast.cashflow.infra;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import by.bankagent.contracts.bankadapter.BalancesResponse;
import by.bankagent.contracts.bankadapter.Payment;
import by.bankagent.contracts.common.Money;
import by.bankagent.forecast.cashflow.AccountFunds;
import by.bankagent.forecast.cashflow.BankDataSource;
import by.bankagent.forecast.cashflow.BankDocument;
import by.bankagent.forecast.cashflow.ClientFunds;
import by.bankagent.forecast.cashflow.ForecastProperties;
import by.bankagent.forecast.cashflow.Recipient;
import by.bankagent.forecast.cashflow.UnavailableFunds;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/** Reads bank data through {@code bank-adapter} and turns its DTOs into the forecast's own types. */
@Component
class BankAdapterDataSource implements BankDataSource {

    private final BankAdapterClient client;
    private final ZoneId zone;

    BankAdapterDataSource(BankAdapterClient client, ForecastProperties properties) {
        this.client = client;
        this.zone = properties.zone();
    }

    @Override
    public ClientFunds funds(long clientId) {
        BalancesResponse response = client.balances(clientId);
        return new ClientFunds(
                response.balances().stream()
                        .map(balance -> new AccountFunds(balance.account(), balance.currency(), balance.balance().amount()))
                        .toList(),
                response.unavailable().stream()
                        .map(account -> new UnavailableFunds(account.account(), account.reason(), account.message()))
                        .toList());
    }

    @Override
    public List<BankDocument> documentsSince(long clientId, LocalDate from) {
        return client.payments(clientId, from.toString()).items().stream()
                .map(this::document)
                .flatMap(Optional::stream)
                .toList();
    }

    private Optional<BankDocument> document(Payment payment) {
        return state(payment).map(state -> new BankDocument(
                payment.documentId(),
                state,
                payment.reference(),
                payment.documentDate(),
                bankDate(payment.executedAt()),
                amount(payment.amount()),
                payment.currency(),
                payment.payerAccount(),
                new Recipient(payment.recipientUnp(), payment.recipientName()),
                payment.purpose()));
    }

    /** Drafts, rejected and unsigned documents move no money and are of no use to the forecast. */
    private static Optional<BankDocument.State> state(Payment payment) {
        return switch (payment.status()) {
            case EXECUTED -> Optional.of(BankDocument.State.EXECUTED);
            case ACCEPTED -> Optional.of(BankDocument.State.ACCEPTED);
            case DRAFT, READY_TO_SIGN, AWAITING_SECOND_SIGNATURE, REJECTED, UNKNOWN -> Optional.empty();
        };
    }

    private @Nullable LocalDate bankDate(@Nullable Instant moment) {
        return moment == null ? null : LocalDate.ofInstant(moment, zone);
    }

    private static @Nullable BigDecimal amount(@Nullable Money money) {
        return money == null ? null : money.amount();
    }
}
