package by.bankagent.contracts.bankadapter;

import java.util.List;

/**
 * @param unavailable accounts the bank failed to answer for; they are not part of {@code totals}
 * @param totals      one entry per currency, computed over {@code balances}
 */
public record BalancesResponse(
        long clientId,
        List<AccountBalance> balances,
        List<UnavailableAccount> unavailable,
        List<CurrencyTotal> totals) {

    public BalancesResponse {
        balances = List.copyOf(balances);
        unavailable = List.copyOf(unavailable);
        totals = List.copyOf(totals);
    }
}
