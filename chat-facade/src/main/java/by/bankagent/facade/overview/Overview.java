package by.bankagent.facade.overview;

import java.util.List;

import by.bankagent.contracts.bankadapter.AccountBalance;
import by.bankagent.contracts.bankadapter.CurrencyTotal;
import by.bankagent.contracts.bankadapter.Payment;
import by.bankagent.contracts.bankadapter.UnavailableAccount;

/**
 * Data of the side panel. A part the bank did not give is empty and named among the unavailable ones.
 *
 * @param unavailableAccounts accounts whose balance the bank did not return
 * @param totals              sum of the returned balances per currency
 * @param recentPayments      newest first
 * @param unavailableSections parts that could not be read at all
 */
public record Overview(
        List<AccountBalance> balances,
        List<UnavailableAccount> unavailableAccounts,
        List<CurrencyTotal> totals,
        List<Payment> recentPayments,
        List<UnavailableSection> unavailableSections) {

    public Overview {
        balances = List.copyOf(balances);
        unavailableAccounts = List.copyOf(unavailableAccounts);
        totals = List.copyOf(totals);
        recentPayments = List.copyOf(recentPayments);
        unavailableSections = List.copyOf(unavailableSections);
    }

    public enum Section {
        BALANCES,
        RECENT_PAYMENTS
    }

    /**
     * @param code    code of the error that made the section unavailable
     * @param message text of that error for the user
     */
    public record UnavailableSection(Section section, String code, String message) {
    }
}
