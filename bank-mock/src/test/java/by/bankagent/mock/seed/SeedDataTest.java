package by.bankagent.mock.seed;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import by.bankagent.mock.client.ClientProfile;
import by.bankagent.mock.counterparty.Counterparty;
import by.bankagent.mock.support.Seeds;
import org.junit.jupiter.api.Test;

class SeedDataTest {

    private final SeedData seed = Seeds.load();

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
}
