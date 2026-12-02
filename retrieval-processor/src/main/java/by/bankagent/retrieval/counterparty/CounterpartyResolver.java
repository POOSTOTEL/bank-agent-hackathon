package by.bankagent.retrieval.counterparty;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import by.bankagent.contracts.retrieval.CounterpartyAccount;
import by.bankagent.contracts.retrieval.CounterpartyCandidate;
import by.bankagent.contracts.retrieval.MatchMethod;
import by.bankagent.contracts.retrieval.ResolveCounterpartyRequest;
import by.bankagent.contracts.retrieval.ResolveCounterpartyResponse;
import by.bankagent.platform.error.ApiException;
import by.bankagent.retrieval.counterparty.CounterpartyQuery.ByAccount;
import by.bankagent.retrieval.counterparty.CounterpartyQuery.ByName;
import by.bankagent.retrieval.counterparty.CounterpartyQuery.ByUnp;
import by.bankagent.retrieval.counterparty.infra.CounterpartyIndexRepository;
import by.bankagent.retrieval.counterparty.infra.SemanticModels;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Finds the counterparty a user means. A UNP or an account number is looked up exactly; a name goes
 * through trigram search and vector search, and the best of the union are scored by the reranker.
 * Without {@code llm-service} the search still works on trigrams and marks the answer as degraded.
 */
@Service
public class CounterpartyResolver {

    private static final Logger log = LoggerFactory.getLogger(CounterpartyResolver.class);

    private static final double EXACT_MATCH_SCORE = 1.0;
    private static final double SCORE_PRECISION = 1000.0;

    private final CounterpartyIndex index;
    private final CounterpartyIndexRepository repository;
    private final SemanticModels semantics;
    private final ResolveProperties settings;

    public CounterpartyResolver(
            CounterpartyIndex index,
            CounterpartyIndexRepository repository,
            SemanticModels semantics,
            ResolveProperties settings) {
        this.index = index;
        this.repository = repository;
        this.semantics = semantics;
        this.settings = settings;
    }

    /**
     * @param query null or blank lists the counterparties of the client by name, up to the limit or
     *              {@link ResolveCounterpartyRequest#MAX_LIMIT}
     */
    public ResolveCounterpartyResponse resolve(long clientId, @Nullable String query, @Nullable Integer requestedLimit) {
        index.ensureFresh(clientId);
        if (query == null || query.isBlank()) {
            return listing(clientId, requestedLimit == null ? ResolveCounterpartyRequest.MAX_LIMIT : requestedLimit);
        }
        int limit = requestedLimit == null ? settings.defaultLimit() : requestedLimit;
        return switch (CounterpartyQuery.parse(query)) {
            case ByUnp byUnp -> exact(
                    query, byCounterparty(repository.findByUnp(clientId, byUnp.unp())), MatchMethod.EXACT_UNP, limit);
            case ByAccount byAccount -> exact(
                    query, byCounterparty(repository.findByAccount(clientId, byAccount.account())),
                    MatchMethod.EXACT_ACCOUNT, limit);
            case ByName byName -> byName(clientId, query, byName.normalizedName(), limit);
        };
    }

    private ResolveCounterpartyResponse listing(long clientId, int limit) {
        List<CounterpartyCandidate> candidates = byCounterparty(repository.listByName(clientId, limit)).values().stream()
                .map(entries -> candidate(entries.getFirst().name(), entries, EXACT_MATCH_SCORE, Set.of()))
                .toList();
        return new ResolveCounterpartyResponse("", candidates, List.of(), false, false);
    }

    private ResolveCounterpartyResponse exact(
            String query, Map<String, List<CounterpartyEntry>> entriesByUnp, MatchMethod method, int limit) {
        List<CounterpartyCandidate> candidates = entriesByUnp.values().stream()
                .limit(limit)
                .map(entries -> candidate(entries.getFirst().name(), entries, EXACT_MATCH_SCORE, Set.of(method)))
                .toList();
        return new ResolveCounterpartyResponse(
                query, candidates, List.of(), candidates.size() > 1 || severalAccounts(candidates), false);
    }

    private ResolveCounterpartyResponse byName(long clientId, String query, String normalizedName, int limit) {
        if (normalizedName.isEmpty()) {
            return new ResolveCounterpartyResponse(query, List.of(), List.of(), false, false);
        }
        Map<String, FoundCounterparty> found = new LinkedHashMap<>();
        repository.searchByName(clientId, normalizedName, settings.trigramThreshold(), settings.candidatePoolSize())
                .forEach(hit -> foundCounterparty(found, hit, normalizedName).foundBy.add(MatchMethod.TRIGRAM));
        boolean semanticsAvailable = addVectorNeighbours(clientId, normalizedName, found);
        List<ScoredCounterparty> scored = found.values().stream()
                .map(FoundCounterparty::scored)
                .sorted(Comparator.comparingDouble(ScoredCounterparty::preliminaryScore).reversed())
                .toList();
        Optional<List<ScoredCounterparty>> reranked =
                semanticsAvailable ? reranked(query, scored) : Optional.empty();
        CandidateRanking ranking = CandidateRanking.of(reranked.orElse(scored), settings, limit);
        List<CounterpartyCandidate> candidates = candidates(clientId, ranking.candidates());
        boolean degraded = reranked.isEmpty();
        return new ResolveCounterpartyResponse(
                query,
                candidates,
                candidates(clientId, ranking.similar()),
                ranking.closeScores() || severalAccounts(candidates),
                degraded);
    }

    /**
     * @return false when {@code llm-service} could not embed the query
     */
    private boolean addVectorNeighbours(long clientId, String normalizedName, Map<String, FoundCounterparty> found) {
        try {
            Embedding queryEmbedding = semantics.embed(List.of(normalizedName)).getFirst();
            for (EntryHit hit : repository.searchByEmbedding(clientId, queryEmbedding, settings.candidatePoolSize())) {
                FoundCounterparty counterparty = foundCounterparty(found, hit, normalizedName);
                counterparty.foundBy.add(MatchMethod.VECTOR);
                counterparty.vectorSimilarity = Math.max(counterparty.vectorSimilarity, hit.similarity());
            }
            return true;
        } catch (ApiException unavailable) {
            log.warn("Vector search is skipped, llm-service failed with {}", unavailable.errorCode().code());
            return false;
        }
    }

    /**
     * Scores the best counterparties with the reranker.
     *
     * @return empty when {@code llm-service} did not answer; the same scores when it has no reranker
     *         and ranked by embeddings instead, which adds nothing to the vector stage
     */
    private Optional<List<ScoredCounterparty>> reranked(String query, List<ScoredCounterparty> scored) {
        List<ScoredCounterparty> pool = scored.stream().limit(settings.rerankPoolSize()).toList();
        if (pool.isEmpty()) {
            return Optional.of(scored);
        }
        try {
            Optional<List<Double>> relevance =
                    semantics.rerank(query, pool.stream().map(ScoredCounterparty::name).toList());
            if (relevance.isEmpty()) {
                return Optional.of(scored);
            }
            List<ScoredCounterparty> reranked = new ArrayList<>(scored);
            for (int position = 0; position < pool.size(); position++) {
                reranked.set(position, withRelevance(pool.get(position), relevance.get().get(position)));
            }
            return Optional.of(reranked);
        } catch (ApiException unavailable) {
            log.warn("Rerank is skipped, llm-service failed with {}", unavailable.errorCode().code());
            return Optional.empty();
        }
    }

    private static ScoredCounterparty withRelevance(ScoredCounterparty counterparty, double relevance) {
        Set<MatchMethod> foundBy = EnumSet.copyOf(counterparty.foundBy());
        foundBy.add(MatchMethod.RERANK);
        return new ScoredCounterparty(
                counterparty.unp(), counterparty.name(), counterparty.nameSimilarity(),
                counterparty.vectorSimilarity(), relevance, foundBy);
    }

    private static FoundCounterparty foundCounterparty(
            Map<String, FoundCounterparty> found, EntryHit hit, String normalizedQuery) {
        FoundCounterparty counterparty =
                found.computeIfAbsent(hit.entry().unp(), unp -> new FoundCounterparty(unp, hit.entry().name()));
        double nameSimilarity = NameSimilarity.score(normalizedQuery, hit.entry().normalizedName());
        if (nameSimilarity > counterparty.nameSimilarity) {
            counterparty.nameSimilarity = nameSimilarity;
            counterparty.name = hit.entry().name();
        }
        return counterparty;
    }

    private List<CounterpartyCandidate> candidates(long clientId, List<ScoredCounterparty> ranked) {
        if (ranked.isEmpty()) {
            return List.of();
        }
        Map<String, List<CounterpartyEntry>> entriesByUnp = byCounterparty(
                repository.findByUnps(clientId, ranked.stream().map(ScoredCounterparty::unp).toList()));
        // A counterparty found a moment ago is skipped if a concurrent refresh has just removed it from the index.
        return ranked.stream()
                .filter(counterparty -> entriesByUnp.containsKey(counterparty.unp()))
                .map(counterparty -> candidate(
                        counterparty.name(), entriesByUnp.get(counterparty.unp()),
                        counterparty.score(), counterparty.foundBy()))
                .toList();
    }

    /**
     * @param entries all index entries of one UNP, directory entries first
     */
    private static CounterpartyCandidate candidate(
            String name, List<CounterpartyEntry> entries, double score, Set<MatchMethod> foundBy) {
        CounterpartyEntry first = entries.getFirst();
        List<CounterpartyAccount> accounts = entries.stream()
                .map(entry -> new CounterpartyAccount(
                        entry.account(), entry.counterpartyId(), entry.bankName(), entry.bankBic()))
                .toList();
        return new CounterpartyCandidate(
                name,
                first.unp(),
                first.counterpartyId(),
                first.sourceDocumentId(),
                accounts,
                Math.round(score * SCORE_PRECISION) / SCORE_PRECISION,
                foundBy.stream().sorted().toList());
    }

    private static Map<String, List<CounterpartyEntry>> byCounterparty(List<CounterpartyEntry> entries) {
        return entries.stream()
                .collect(Collectors.groupingBy(CounterpartyEntry::unp, LinkedHashMap::new, Collectors.toList()));
    }

    private static boolean severalAccounts(List<CounterpartyCandidate> candidates) {
        return !candidates.isEmpty() && candidates.getFirst().accounts().size() > 1;
    }

    /** What the search stages have found about one UNP so far. */
    private static final class FoundCounterparty {

        private final String unp;
        private final Set<MatchMethod> foundBy = EnumSet.noneOf(MatchMethod.class);
        private String name;
        private double nameSimilarity;
        private double vectorSimilarity;

        private FoundCounterparty(String unp, String name) {
            this.unp = unp;
            this.name = name;
        }

        private ScoredCounterparty scored() {
            return new ScoredCounterparty(unp, name, nameSimilarity, vectorSimilarity, null, foundBy);
        }
    }
}
