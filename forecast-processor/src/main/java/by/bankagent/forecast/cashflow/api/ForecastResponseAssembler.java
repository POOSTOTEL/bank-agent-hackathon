package by.bankagent.forecast.cashflow.api;

import by.bankagent.contracts.bankadapter.AccountBalance;
import by.bankagent.contracts.bankadapter.UnavailableAccount;
import by.bankagent.contracts.common.Money;
import by.bankagent.contracts.forecast.BalancePoint;
import by.bankagent.contracts.forecast.ExpectedDebit;
import by.bankagent.contracts.forecast.ForecastResponse;
import by.bankagent.forecast.cashflow.CashFlowForecast;
import by.bankagent.forecast.cashflow.ExpectedOutflow;
import by.bankagent.forecast.cashflow.ForecastReport;
import by.bankagent.forecast.cashflow.Recipient;

final class ForecastResponseAssembler {

    private ForecastResponseAssembler() {
    }

    static ForecastResponse response(ForecastReport report) {
        CashFlowForecast forecast = report.forecast();
        ForecastExplanation explanation = new ForecastExplanation(report);
        return new ForecastResponse(
                report.calculatedAt(),
                report.today(),
                report.horizonTo(),
                report.currency(),
                report.funds().stream()
                        .map(funds -> new AccountBalance(funds.account(), funds.currency(), new Money(funds.balance())))
                        .toList(),
                report.unavailableFunds().stream()
                        .map(funds -> new UnavailableAccount(funds.account(), funds.reason(), funds.message()))
                        .toList(),
                new Money(forecast.currentBalance()),
                forecast.outflows().stream().map(ForecastResponseAssembler::expectedDebit).toList(),
                new Money(forecast.totalOutflow()),
                new Money(forecast.projectedBalance()),
                forecast.enough(),
                new Money(forecast.shortfall()),
                forecast.granularity(),
                forecast.balanceLine().stream()
                        .map(snapshot -> new BalancePoint(snapshot.date(), new Money(snapshot.balance())))
                        .toList(),
                explanation.facts(),
                explanation.assumptions(),
                explanation.gaps());
    }

    private static ExpectedDebit expectedDebit(ExpectedOutflow outflow) {
        Recipient recipient = outflow.recipient();
        return new ExpectedDebit(
                outflow.date(),
                new Money(outflow.amount()),
                outflow.account(),
                recipient == null ? null : recipient.name(),
                recipient == null ? null : recipient.unp(),
                outflow.description(),
                outflow.basis(),
                outflow.confidence(),
                outflow.sourceDocumentIds());
    }
}
