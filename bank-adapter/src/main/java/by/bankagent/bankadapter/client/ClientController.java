package by.bankagent.bankadapter.client;

import by.bankagent.contracts.bankadapter.BankAdapterApi;
import by.bankagent.contracts.bankadapter.ClientProfile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ClientController {

    private final ClientProfileService profiles;

    ClientController(ClientProfileService profiles) {
        this.profiles = profiles;
    }

    @GetMapping(BankAdapterApi.CLIENT)
    ClientProfile profile(@PathVariable long clientId) {
        return profiles.profile(clientId);
    }
}
