package by.bankagent.retrieval.glossary.api;

import by.bankagent.contracts.retrieval.GlossaryTermList;
import by.bankagent.contracts.retrieval.NormalizeTextRequest;
import by.bankagent.contracts.retrieval.NormalizeTextResponse;
import by.bankagent.contracts.retrieval.RetrievalProcessorApi;
import by.bankagent.retrieval.glossary.GlossaryService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class GlossaryController {

    private final GlossaryService glossary;

    GlossaryController(GlossaryService glossary) {
        this.glossary = glossary;
    }

    @PostMapping(RetrievalProcessorApi.NORMALIZE_TEXT)
    NormalizeTextResponse normalize(@Valid @RequestBody NormalizeTextRequest request) {
        return glossary.normalize(request.text());
    }

    @GetMapping(RetrievalProcessorApi.GLOSSARY_TERMS)
    GlossaryTermList terms() {
        return new GlossaryTermList(glossary.terms());
    }

    @PutMapping(RetrievalProcessorApi.GLOSSARY_TERMS)
    GlossaryTermList save(@Valid @RequestBody GlossaryTermList terms) {
        return new GlossaryTermList(glossary.save(terms.items()));
    }
}
