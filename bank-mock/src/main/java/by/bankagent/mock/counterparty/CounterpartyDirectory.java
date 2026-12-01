package by.bankagent.mock.counterparty;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import by.bankagent.mock.seed.SeedData;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

@Component
class CounterpartyDirectory {

    private final List<Counterparty> counterparties;
    private final List<SeedData.ClientCounterparty> links;

    CounterpartyDirectory(SeedData seed) {
        this.counterparties = seed.counterparties();
        this.links = seed.clientCounterparties();
    }

    List<Counterparty> find(long clientId, @Nullable String unp, @Nullable String nameFragment) {
        Set<String> linkedIds = links.stream()
                .filter(link -> link.clientId() == clientId)
                .map(SeedData.ClientCounterparty::counterpartyId)
                .collect(Collectors.toSet());
        return counterparties.stream()
                .filter(counterparty -> linkedIds.contains(counterparty.id()))
                .filter(counterparty -> unp == null || counterparty.unp().equals(unp))
                .filter(counterparty -> nameFragment == null || containsIgnoreCase(counterparty.name(), nameFragment))
                .toList();
    }

    private static boolean containsIgnoreCase(String text, String fragment) {
        return text.toLowerCase(Locale.ROOT).contains(fragment.toLowerCase(Locale.ROOT));
    }
}
