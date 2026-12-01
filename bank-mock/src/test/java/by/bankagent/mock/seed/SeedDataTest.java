package by.bankagent.mock.seed;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;

import by.bankagent.mock.client.ClientProfile;
import by.bankagent.mock.counterparty.Counterparty;
import by.bankagent.mock.support.Seeds;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SeedDataTest {

    private final SeedData seed = Seeds.organizers();

    @Test
    void readsClientProfiles() {
        assertThat(seed.clients()).hasSize(10)
                .extracting(ClientProfile::id)
                .startsWith(2000000020L, 2000000021L)
                .endsWith(2000000034L);
    }

    @Test
    void readsBalances() {
        assertThat(seed.balances()).hasSize(15)
                .first()
                .isEqualTo(new SeedData.Balance(2000000020L, "BY02BPSB30121962750139330010", new BigDecimal("24950")));
    }

    @Test
    void readsCounterpartiesWithSnakeCaseIdentifier() {
        assertThat(seed.counterparties()).hasSize(15)
                .first()
                .isEqualTo(new Counterparty("CP-001", "ООО Альфа", "200000101", "BY02BPSB30121962750139330000",
                        "ОАО 'СБЕР БАНК' Г.МИНСК", "BPSBBY2X"));
    }

    @Test
    void readsLinksBetweenClientsAndCounterparties() {
        assertThat(seed.clientCounterparties()).hasSize(15)
                .contains(new SeedData.ClientCounterparty(2000000030L, "CP-008"));
    }

    @Test
    void readsDocumentsOfEveryClientFromItsOwnFile() {
        assertThat(seed.documentsByClient()).containsOnlyKeys(
                2000000020L, 2000000021L, 2000000022L, 2000000030L, 2000000031L, 2000000032L);
        assertThat(seed.documentsByClient().get(2000000030L)).hasSize(8);
    }

    @Test
    void readsSeedFilesFromConfiguredDirectory(@TempDir Path directory) throws IOException {
        Files.writeString(directory.resolve("clients.json"), "[]");
        Files.writeString(directory.resolve("counterparties.json"), "[]");
        Files.writeString(directory.resolve("client_counterparties.json"),
                "[{\"clientId\": 2000000099, \"counterpartyId\": \"CP-099\"}]");
        Files.writeString(directory.resolve("balances.json"),
                "[{\"clientId\": 2000000099, \"accountNumber\": \"BY66BPSB30121962750139330012\","
                        + " \"balance\": \"7.50\"}]");
        Files.createDirectory(directory.resolve("documents"));
        Files.writeString(directory.resolve("documents").resolve("2000000099.json"), "[]");

        SeedData configured = Seeds.at(directory.toUri().toString());

        assertThat(configured.clients()).isEmpty();
        assertThat(configured.counterparties()).isEmpty();
        assertThat(configured.clientCounterparties())
                .containsExactly(new SeedData.ClientCounterparty(2000000099L, "CP-099"));
        assertThat(configured.balances()).containsExactly(
                new SeedData.Balance(2000000099L, "BY66BPSB30121962750139330012", new BigDecimal("7.50")));
        assertThat(configured.documentsByClient()).containsOnlyKeys(2000000099L);
    }

    @Test
    void acceptsLocationWithoutTrailingSlash() {
        SeedData withoutSlash = Seeds.at("classpath:seed-organizers");

        assertThat(withoutSlash.clients()).hasSize(10);
        assertThat(withoutSlash.documentsByClient()).hasSize(6);
    }
}
