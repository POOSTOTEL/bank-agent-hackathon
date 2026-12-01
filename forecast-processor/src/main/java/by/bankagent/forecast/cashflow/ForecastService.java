package by.bankagent.forecast.cashflow;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

import by.bankagent.contracts.common.CommonErrorCode;
import by.bankagent.contracts.forecast.ForecastErrorCode;
import by.bankagent.platform.error.ApiException;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Reads the client's balances and payment history from the bank and computes the cash flow forecast. */
@Service
public class ForecastService {

    private static final Logger log = LoggerFactory.getLogger(ForecastService.class);
    private static final DateTimeFormatter MESSAGE_DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private final BankDataSource bank;
    private final ForecastProperties properties;
    private final Clock clock;
    private final HorizonPolicy horizonPolicy;
    private final CashFlowForecaster forecaster;

    public ForecastService(BankDataSource bank, ForecastProperties properties, Clock clock) {
        this.bank = bank;
        this.properties = properties;
        this.clock = clock;
        this.horizonPolicy = new HorizonPolicy(properties.maxHorizonDays());
        this.forecaster = new CashFlowForecaster(properties.regularity(), properties.dailyLineMaxDays());
    }

    public ForecastReport forecast(long clientId, ForecastQuery query) {
        Instant calculatedAt = clock.instant();
        LocalDate today = LocalDate.ofInstant(calculatedAt, properties.zone());
        LocalDate horizonTo = horizonPolicy.lastDay(today, query.horizonDays(), query.horizonDate());
        query.plannedDebits().forEach(planned -> requireValid(planned, today, horizonTo));

        ClientFunds requestedFunds = requestedFunds(bank.funds(clientId), query.account());
        LocalDate historyFrom = today.minusMonths(properties.historyMonths());
        PaymentHistory history = PaymentHistory.of(
                bank.documentsSince(clientId, historyFrom), properties.currency(), query.account());

        List<AccountFunds> funds = requestedFunds.available().stream().filter(this::isInForecastCurrency).toList();
        CashFlowForecast forecast = forecaster.forecast(new ForecastInput(
                today, horizonTo, funds, history.executed(), history.accepted(), query.plannedDebits()));
        log.info("Forecast to {} computed: {} expected debits, enough={}",
                horizonTo, forecast.outflows().size(), forecast.enough());
        return new ForecastReport(
                calculatedAt,
                today,
                horizonTo,
                historyFrom,
                today.minusMonths(properties.shortHistoryMonths()),
                properties.currency(),
                funds,
                requestedFunds.available().stream().filter(account -> !isInForecastCurrency(account)).toList(),
                requestedFunds.unavailable(),
                history,
                query.plannedDebits(),
                forecast);
    }

    private static void requireValid(PlannedDebit planned, LocalDate today, LocalDate horizonTo) {
        boolean amountValid = planned.amount().signum() > 0
                && planned.amount().stripTrailingZeros().scale() <= Kopecks.SCALE;
        boolean dateValid = planned.date() == null
                || !planned.date().isBefore(today) && !planned.date().isAfter(horizonTo);
        if (!amountValid || !dateValid) {
            throw new ApiException(
                    ForecastErrorCode.PLANNED_PAYMENT_INVALID, MESSAGE_DATE.format(today), MESSAGE_DATE.format(horizonTo));
        }
    }

    /**
     * Narrows the balances to the requested account. When the bank returned none of the balances asked
     * for, its error is passed on: a forecast from an unknown balance would look like a forecast from zero.
     */
    private static ClientFunds requestedFunds(ClientFunds all, @Nullable String account) {
        List<AccountFunds> available = all.available().stream()
                .filter(funds -> account == null || account.equals(funds.account()))
                .toList();
        List<UnavailableFunds> unavailable = all.unavailable().stream()
                .filter(funds -> account == null || account.equals(funds.account()))
                .toList();
        if (available.isEmpty() && !unavailable.isEmpty()) {
            throw new ApiException(unavailable.getFirst().reason());
        }
        if (account != null && available.isEmpty()) {
            throw new ApiException(CommonErrorCode.ACCOUNT_NOT_FOUND);
        }
        return new ClientFunds(available, unavailable);
    }

    private boolean isInForecastCurrency(AccountFunds funds) {
        return properties.currency().equals(funds.currency());
    }
}
