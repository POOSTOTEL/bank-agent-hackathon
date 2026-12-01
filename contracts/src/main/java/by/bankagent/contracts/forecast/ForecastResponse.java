package by.bankagent.contracts.forecast;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import by.bankagent.contracts.bankadapter.AccountBalance;
import by.bankagent.contracts.bankadapter.UnavailableAccount;
import by.bankagent.contracts.common.Assumption;
import by.bankagent.contracts.common.DataGap;
import by.bankagent.contracts.common.Fact;
import by.bankagent.contracts.common.Money;

/**
 * Forecast of whether the money is enough. Every number is computed by the service; the model only words it.
 *
 * @param calculatedAt        moment the balances were read
 * @param horizonFrom         first day of the horizon (today)
 * @param horizonTo           last day of the horizon, inclusive
 * @param currency            ISO 4217 alphabetic code of all amounts
 * @param balances            current balances the forecast starts from
 * @param unavailableAccounts accounts whose balance the bank did not return; they are also named in {@code gaps}
 * @param currentBalance      sum of {@code balances}
 * @param expectedDebits      ordered by date
 * @param projectedBalance    {@code currentBalance - totalExpectedDebits}
 * @param enough              {@code projectedBalance} never drops below zero within the horizon
 * @param shortfall           the largest deficit within the horizon; zero when {@code enough}
 * @param balanceLine         projected balance over the horizon, one point per {@code granularity} step
 * @param facts               balances, payments found and their sums, each with its source
 * @param assumptions         every assumption as a separate entry with its basis and caveat
 * @param gaps                what the data lacks and how that affects the conclusion
 */
public record ForecastResponse(
        Instant calculatedAt,
        LocalDate horizonFrom,
        LocalDate horizonTo,
        String currency,
        List<AccountBalance> balances,
        List<UnavailableAccount> unavailableAccounts,
        Money currentBalance,
        List<ExpectedDebit> expectedDebits,
        Money totalExpectedDebits,
        Money projectedBalance,
        boolean enough,
        Money shortfall,
        ForecastGranularity granularity,
        List<BalancePoint> balanceLine,
        List<Fact> facts,
        List<Assumption> assumptions,
        List<DataGap> gaps) {

    public ForecastResponse {
        balances = List.copyOf(balances);
        unavailableAccounts = List.copyOf(unavailableAccounts);
        expectedDebits = List.copyOf(expectedDebits);
        balanceLine = List.copyOf(balanceLine);
        facts = List.copyOf(facts);
        assumptions = List.copyOf(assumptions);
        gaps = List.copyOf(gaps);
    }
}
