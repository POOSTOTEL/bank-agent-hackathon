package by.bankagent.mock.seed;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import by.bankagent.mock.client.ClientProfile;
import by.bankagent.mock.common.BankMockProperties;
import by.bankagent.mock.counterparty.Counterparty;
import by.bankagent.mock.document.DocumentView;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/** Synthetic bank data read from the directory configured as {@code bank-mock.seed.location}. */
@Component
public class SeedData {

    private static final String SEPARATOR = "/";

    private final ResourcePatternResolver resources;
    private final ObjectMapper objectMapper;
    private final String root;

    public SeedData(ResourcePatternResolver resources, ObjectMapper objectMapper, BankMockProperties properties) {
        this.resources = resources;
        this.objectMapper = objectMapper;
        this.root = asDirectory(properties.seed().location());
    }

    public List<ClientProfile> clients() {
        return read(resources.getResource(root + "clients.json"), new TypeReference<>() { });
    }

    public List<Balance> balances() {
        return read(resources.getResource(root + "balances.json"), new TypeReference<>() { });
    }

    public List<Counterparty> counterparties() {
        return read(resources.getResource(root + "counterparties.json"), new TypeReference<>() { });
    }

    public List<ClientCounterparty> clientCounterparties() {
        return read(resources.getResource(root + "client_counterparties.json"), new TypeReference<>() { });
    }

    public Map<Long, List<DocumentView>> documentsByClient() {
        Map<Long, List<DocumentView>> documents = new LinkedHashMap<>();
        for (Resource file : documentFiles()) {
            long clientId = Long.parseLong(file.getFilename().replace(".json", ""));
            documents.put(clientId, read(file, new TypeReference<>() { }));
        }
        return documents;
    }

    private static String asDirectory(String location) {
        return location.endsWith(SEPARATOR) ? location : location + SEPARATOR;
    }

    private Resource[] documentFiles() {
        try {
            return resources.getResources(root + "documents/*.json");
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot list seed documents", e);
        }
    }

    private <T> T read(Resource resource, TypeReference<T> type) {
        try (InputStream content = resource.getInputStream()) {
            return objectMapper.readValue(content, type);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read seed file " + resource, e);
        }
    }

    public record Balance(long clientId, String accountNumber, BigDecimal balance) {
    }

    public record ClientCounterparty(long clientId, String counterpartyId) {
    }
}
