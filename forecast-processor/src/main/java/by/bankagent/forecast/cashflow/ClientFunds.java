package by.bankagent.forecast.cashflow;

import java.util.List;

public record ClientFunds(List<AccountFunds> available, List<UnavailableFunds> unavailable) {

    public ClientFunds {
        available = List.copyOf(available);
        unavailable = List.copyOf(unavailable);
    }
}
