package by.bankagent.retrieval.counterparty;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import by.bankagent.platform.error.ApiException;
import by.bankagent.retrieval.counterparty.infra.BankDirectory;
import by.bankagent.retrieval.counterparty.infra.CounterpartyIndexRepository;
import by.bankagent.retrieval.counterparty.infra.SemanticModels;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Keeps the search index of a client's counterparties up to date with the bank: rebuilt on request
 * and lazily, on the first search after its time to live has passed.
 */
@Service
public class CounterpartyIndex {

    private static final Logger log = LoggerFactory.getLogger(CounterpartyIndex.class);

    private final BankDirectory bank;
    private final SemanticModels semantics;
    private final CounterpartyIndexRepository repository;
    private final IndexProperties settings;
    private final Clock clock;

    public CounterpartyIndex(
            BankDirectory bank,
            SemanticModels semantics,
            CounterpartyIndexRepository repository,
            IndexProperties settings,
            Clock clock) {
        this.bank = bank;
        this.semantics = semantics;
        this.repository = repository;
        this.settings = settings;
        this.clock = clock;
    }

    /**
     * Rebuilds the index if the client has none or it has expired. An expired index stays in use when
     * the bank is temporarily unreachable; without any index the failure is passed on to the caller.
     */
    public void ensureFresh(long clientId) {
        Optional<IndexState> state = repository.findState(clientId);
        if (state.isPresent() && !expired(state.get())) {
            return;
        }
        try {
            refresh(clientId);
        } catch (ApiException failure) {
            if (state.isEmpty() || !failure.errorCode().retryable()) {
                throw failure;
            }
            log.warn("Serving the expired counterparty index of client {}: refresh failed with {}",
                    clientId, failure.errorCode().code());
        }
    }

    /** Reads the directory and the payment history from the bank and replaces the index of the client. */
    public IndexState refresh(long clientId) {
        LocalDate historyStart = LocalDate.now(clock.withZone(settings.zone())).minus(settings.historyDepth());
        List<CounterpartyEntry> entries =
                IndexContent.of(bank.directory(clientId), bank.paidRecipients(clientId, historyStart));
        repository.replaceEntries(clientId, entries);
        boolean embedded = embedNewNames(clientId, entries.size());
        IndexState state = new IndexState(clock.instant(), entries.size(), embedded);
        repository.saveState(clientId, state);
        log.info("Counterparty index of client {} refreshed: {} entries, embedded: {}",
                clientId, entries.size(), embedded);
        return state;
    }

    private boolean expired(IndexState state) {
        Instant now = clock.instant();
        if (!now.isBefore(state.refreshedAt().plus(settings.ttl()))) {
            return true;
        }
        return !state.embedded() && !now.isBefore(state.refreshedAt().plus(settings.embeddingRetryInterval()));
    }

    /**
     * @return false when {@code llm-service} could not embed the names: the index then works on trigrams only
     */
    private boolean embedNewNames(long clientId, int entries) {
        int batches = entries / settings.embeddingBatchSize() + 1;
        try {
            for (int batch = 0; batch < batches; batch++) {
                List<String> names = repository.findNamesWithoutEmbedding(clientId, settings.embeddingBatchSize());
                if (names.isEmpty()) {
                    return true;
                }
                repository.saveEmbeddings(clientId, names, semantics.embed(names));
            }
            return repository.findNamesWithoutEmbedding(clientId, 1).isEmpty();
        } catch (ApiException unavailable) {
            log.warn("Counterparty names of client {} are left without embeddings: {}",
                    clientId, unavailable.errorCode().code());
            return false;
        }
    }
}
