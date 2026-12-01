package by.bankagent.mock.counterparty;

import java.util.List;
import java.util.regex.Pattern;

import by.bankagent.mock.client.ClientDirectory;
import by.bankagent.mock.common.ApiException;
import by.bankagent.mock.common.BankEndpoint;
import by.bankagent.mock.common.BankOperation;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class CounterpartyController {

    private static final Pattern TAX_NUMBER = Pattern.compile("[0-9A-Za-z]+");

    private final ClientDirectory clients;
    private final CounterpartyDirectory counterparties;

    CounterpartyController(ClientDirectory clients, CounterpartyDirectory counterparties) {
        this.clients = clients;
        this.counterparties = counterparties;
    }

    @GetMapping("/api/v1/clients/{id}/counterparties")
    @BankEndpoint(BankOperation.COUNTERPARTIES)
    List<Counterparty> counterparties(@PathVariable long id,
                                      @RequestParam(required = false) @Nullable String unp,
                                      @RequestParam(required = false) @Nullable String name) {
        clients.require(id);
        if (unp != null && !TAX_NUMBER.matcher(unp).matches()) {
            throw ApiException.badRequest("Некорректное значение параметра unp: " + unp);
        }
        return counterparties.find(id, unp, name);
    }
}
