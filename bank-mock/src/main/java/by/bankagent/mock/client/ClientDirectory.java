package by.bankagent.mock.client;

import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import by.bankagent.mock.common.ApiException;
import by.bankagent.mock.seed.SeedData;
import org.springframework.stereotype.Component;

@Component
public class ClientDirectory {

    private final Map<Long, ClientProfile> clients;

    public ClientDirectory(SeedData seed) {
        this.clients = seed.clients().stream().collect(Collectors.toMap(ClientProfile::id, Function.identity()));
    }

    public ClientProfile require(long clientId) {
        ClientProfile client = clients.get(clientId);
        if (client == null) {
            throw ApiException.notFound("CLIENT_NOT_FOUND", "Клиент с id=" + clientId + " не найден");
        }
        return client;
    }
}
