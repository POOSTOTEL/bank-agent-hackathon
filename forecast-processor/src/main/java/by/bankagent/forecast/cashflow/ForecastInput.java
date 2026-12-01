package by.bankagent.forecast.cashflow;

import java.time.LocalDate;
import java.util.List;

/**
 * Everything the forecast is computed from.
 *
 * @param horizonTo last day of the horizon, inclusive
 * @param funds     balances the forecast starts from
 */
public record ForecastInput(
        LocalDate today,
        LocalDate horizonTo,
        List<AccountFunds> funds,
        List<ExecutedPayment> executedPayments,
        List<AcceptedDocument> acceptedDocuments,
        List<PlannedDebit> plannedDebits) {

    public ForecastInput {
        funds = List.copyOf(funds);
        executedPayments = List.copyOf(executedPayments);
        acceptedDocuments = List.copyOf(acceptedDocuments);
        plannedDebits = List.copyOf(plannedDebits);
    }
}
