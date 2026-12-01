package by.bankagent.mock.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import by.bankagent.mock.common.ApiException;
import by.bankagent.mock.support.Seeds;
import org.junit.jupiter.api.Test;

class DocumentStoreTest {

    private static final long VASIN = 2000000020L;

    private final DocumentStore store = new DocumentStore(Seeds.organizers());

    @Test
    void startsWithDocumentsFromSeedData() {
        assertThat(store.findAll()).hasSize(30);
        assertThat(store.findByClient(VASIN)).extracting(PaymentDocument::id)
                .containsExactly(20095192L, 20095193L, 20095194L, 20095195L, 20095196L, 20095197L);
    }

    @Test
    void keepsRequisitesAndStateOfSeedDocument() {
        PaymentDocument document = store.require(VASIN, 20095193L);

        assertThat(document.toView().attributes()).hasSize(19);
        assertThat(document.requisite(PaymentAttribute.COMMON_COLUMNS_AMOUNT)).isEqualTo("840.50");
        assertThat(document.status()).isEqualTo(DocumentStatus.EXECUTED);
        assertThat(document.statusDescription()).isNull();
        assertThat(document.isFavorite()).isTrue();
        assertThat(document.isEditable()).isFalse();
    }

    @Test
    void numbersNewDocumentsAfterTheLastSeedDocument() {
        PaymentDocument added = store.add(id -> PaymentDocument.fromSeed(VASIN, viewWithId(id)));

        assertThat(added.id()).isEqualTo(20095222L);
        assertThat(store.require(VASIN, 20095222L)).isSameAs(added);
    }

    @Test
    void doesNotFindDocumentUnderAnotherClient() {
        assertThatThrownBy(() -> store.require(2000000021L, 20095192L))
                .isInstanceOf(ApiException.class)
                .hasMessage("Документ id=20095192 не найден у клиента id=2000000021");
    }

    @Test
    void resetDropsAddedDocumentsAndRestartsNumbering() {
        store.add(id -> PaymentDocument.fromSeed(VASIN, viewWithId(id)));

        store.reset();

        assertThat(store.findAll()).hasSize(30);
        assertThat(store.add(id -> PaymentDocument.fromSeed(VASIN, viewWithId(id))).id()).isEqualTo(20095222L);
    }

    private DocumentView viewWithId(long id) {
        DocumentView template = store.findAll().getFirst().toView();
        return new DocumentView(id, template.attributes(), template.docType(), template.status(),
                template.customerCreatorId(), template.postClientCreatorId(), template.serviceType(), false);
    }
}
