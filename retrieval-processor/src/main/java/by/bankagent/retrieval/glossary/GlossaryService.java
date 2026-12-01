package by.bankagent.retrieval.glossary;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import by.bankagent.contracts.retrieval.GlossaryTerm;
import by.bankagent.contracts.retrieval.NormalizeTextResponse;
import by.bankagent.retrieval.glossary.infra.GlossaryRepository;
import by.bankagent.retrieval.text.WordForms;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The glossary of payment jargon and its use: expanding the terms found in a user's text. */
@Service
public class GlossaryService {

    private final GlossaryRepository repository;

    public GlossaryService(GlossaryRepository repository) {
        this.repository = repository;
    }

    public NormalizeTextResponse normalize(String text) {
        return new TextNormalizer(repository.findAll()).normalize(text);
    }

    public List<GlossaryTerm> terms() {
        return repository.findAll();
    }

    /**
     * Adds the terms, replacing the ones already known in the same language.
     *
     * @return the terms as stored; of several terms that differ only in case or "ё/е" the last one is kept
     */
    @Transactional
    public List<GlossaryTerm> save(List<GlossaryTerm> terms) {
        Map<String, GlossaryTerm> byKey = new LinkedHashMap<>();
        for (GlossaryTerm term : terms) {
            GlossaryTerm cleaned = cleaned(term);
            byKey.put(cleaned.language() + ' ' + termKey(cleaned.term()), cleaned);
        }
        byKey.values().forEach(term -> repository.save(term, termKey(term.term())));
        return List.copyOf(byKey.values());
    }

    private static GlossaryTerm cleaned(GlossaryTerm term) {
        return new GlossaryTerm(
                singleSpaced(term.term()),
                singleSpaced(term.canonical()),
                term.category(),
                WordForms.fold(term.language().strip()));
    }

    private static String termKey(String term) {
        return WordForms.fold(term);
    }

    private static String singleSpaced(String text) {
        return text.strip().replaceAll("\\s+", " ");
    }
}
