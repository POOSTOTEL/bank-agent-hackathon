package by.bankagent.bankadapter.counterparty;

import by.bankagent.contracts.bankadapter.BankAdapterApi;
import by.bankagent.contracts.bankadapter.CounterpartyList;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class CounterpartyController {

    private final CounterpartyService counterparties;

    CounterpartyController(CounterpartyService counterparties) {
        this.counterparties = counterparties;
    }

    @GetMapping(BankAdapterApi.COUNTERPARTIES)
    CounterpartyList counterparties(
            @PathVariable long clientId,
            @RequestParam(name = BankAdapterApi.PARAM_NAME, required = false) @Nullable String name,
            @RequestParam(name = BankAdapterApi.PARAM_UNP, required = false) @Nullable String unp) {
        return counterparties.counterparties(clientId, name, unp);
    }
}
