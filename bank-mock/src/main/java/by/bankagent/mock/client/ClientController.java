package by.bankagent.mock.client;

import by.bankagent.mock.common.BankEndpoint;
import by.bankagent.mock.common.BankOperation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ClientController {

    private final ClientDirectory clients;

    ClientController(ClientDirectory clients) {
        this.clients = clients;
    }

    @GetMapping("/api/v1/clients/{id}")
    @BankEndpoint(BankOperation.CLIENT_PROFILE)
    ClientProfile profile(@PathVariable long id) {
        return clients.require(id);
    }
}
