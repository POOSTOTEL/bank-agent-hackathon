package by.bankagent.contracts.bankadapter;

import java.util.List;

public record CounterpartyList(List<Counterparty> items) {

    public CounterpartyList {
        items = List.copyOf(items);
    }
}
