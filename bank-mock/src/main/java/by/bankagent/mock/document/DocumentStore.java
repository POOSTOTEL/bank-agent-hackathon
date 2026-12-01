package by.bankagent.mock.document;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongFunction;

import by.bankagent.mock.common.ApiException;
import by.bankagent.mock.common.Resettable;
import by.bankagent.mock.seed.SeedData;
import org.springframework.stereotype.Component;

@Component
class DocumentStore implements Resettable {

    private final SeedData seed;
    private final List<PaymentDocument> documents = new ArrayList<>();
    private long lastId;

    DocumentStore(SeedData seed) {
        this.seed = seed;
        reset();
    }

    @Override
    public synchronized void reset() {
        documents.clear();
        seed.documentsByClient().forEach((clientId, views) ->
                views.forEach(view -> documents.add(PaymentDocument.fromSeed(clientId, view))));
        lastId = documents.stream().mapToLong(PaymentDocument::id).max().orElse(0);
    }

    synchronized List<PaymentDocument> findAll() {
        return List.copyOf(documents);
    }

    synchronized List<PaymentDocument> findByClient(long clientId) {
        return documents.stream().filter(document -> document.clientId() == clientId).toList();
    }

    synchronized PaymentDocument require(long clientId, long documentId) {
        return documents.stream()
                .filter(document -> document.id() == documentId && document.clientId() == clientId)
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("DOCUMENT_NOT_FOUND",
                        "Документ id=" + documentId + " не найден у клиента id=" + clientId));
    }

    /** Stores the document built by the factory from the next free identifier. */
    synchronized PaymentDocument add(LongFunction<PaymentDocument> factory) {
        PaymentDocument document = factory.apply(++lastId);
        documents.add(document);
        return document;
    }
}
