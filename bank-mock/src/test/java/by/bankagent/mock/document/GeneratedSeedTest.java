package by.bankagent.mock.document;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import by.bankagent.mock.seed.SeedData;
import by.bankagent.mock.support.Seeds;
import org.junit.jupiter.api.Test;

/** The files written by tools/seed-generator must be exactly what the mock would produce itself. */
class GeneratedSeedTest {

    private final SeedData seed = Seeds.generated();

    @Test
    void everyDocumentIsReturnedByTheMockExactlyAsItIsStored() {
        seed.documentsByClient().forEach((clientId, views) -> {
            for (DocumentView view : views) {
                assertThat(PaymentDocument.fromSeed(clientId, view).toView()).isEqualTo(view);
            }
        });
    }

    @Test
    void draftsDescribeMissingRequisitesTheWayTheMockDoes() {
        List<DocumentView> drafts = documentsIn(DocumentStatus.DRAFT);

        assertThat(drafts).isNotEmpty();
        for (DocumentView view : drafts) {
            PaymentDocument draft = PaymentDocument.fromSeed(view.postClientCreatorId(), view);

            draft.fill(Map.of(), null);

            assertThat(draft.status()).isEqualTo(DocumentStatus.DRAFT);
            assertThat(draft.statusDescription()).isEqualTo(view.status().businessDescription());
        }
    }

    @Test
    void coversEveryStatusTheBankListsForDocuments() {
        assertThat(documentsIn(DocumentStatus.EXECUTED)).isNotEmpty();
        assertThat(documentsIn(DocumentStatus.ACCEPTED)).isNotEmpty();
        assertThat(documentsIn(DocumentStatus.REJECTED)).isNotEmpty();
        assertThat(documentsIn(DocumentStatus.READY_TO_SIGN)).isEmpty();
    }

    @Test
    void newDocumentsAreNumberedAfterTheLastGeneratedOne() {
        DocumentStore store = new DocumentStore(seed);
        long lastSeedId = store.findAll().stream().mapToLong(PaymentDocument::id).max().orElseThrow();
        DocumentView template = store.findAll().getFirst().toView();

        PaymentDocument added = store.add(id -> PaymentDocument.fromSeed(2000000020L, new DocumentView(
                id, template.attributes(), template.docType(), template.status(), template.customerCreatorId(),
                template.postClientCreatorId(), template.serviceType(), false)));

        assertThat(added.id()).isEqualTo(lastSeedId + 1);
        assertThat(store.findAll().stream().map(PaymentDocument::id).distinct()).hasSize(store.findAll().size());
    }

    private List<DocumentView> documentsIn(DocumentStatus status) {
        return seed.documentsByClient().values().stream()
                .flatMap(List::stream)
                .filter(view -> view.status().id() == status.id())
                .toList();
    }
}
