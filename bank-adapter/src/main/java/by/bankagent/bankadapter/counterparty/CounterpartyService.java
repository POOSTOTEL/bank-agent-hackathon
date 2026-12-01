package by.bankagent.bankadapter.counterparty;

import java.util.List;

import by.bankagent.bankadapter.bank.BankCounterparty;
import by.bankagent.bankadapter.bank.BankGateway;
import by.bankagent.contracts.bankadapter.Counterparty;
import by.bankagent.contracts.bankadapter.CounterpartyList;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;

@Service
class CounterpartyService {

    private final BankGateway bank;

    CounterpartyService(BankGateway bank) {
        this.bank = bank;
    }

    /**
     * @param name part of the name, case-insensitive; null - any
     * @param unp  exact UNP; null - any
     */
    CounterpartyList counterparties(long clientId, @Nullable String name, @Nullable String unp) {
        List<Counterparty> items = bank.counterparties(clientId, name, unp).stream()
                .map(CounterpartyService::toCounterparty)
                .toList();
        return new CounterpartyList(items);
    }

    private static Counterparty toCounterparty(BankCounterparty entry) {
        return new Counterparty(
                entry.counterpartyId(), entry.name(), entry.unp(), entry.account(), entry.bank(), entry.bic());
    }
}
