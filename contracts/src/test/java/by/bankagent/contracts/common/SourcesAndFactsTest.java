package by.bankagent.contracts.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class SourcesAndFactsTest {

    @Test
    void paymentDocumentSourceNamesTheBankMethodDocumentAndReference() {
        SourceRef source = SourceRef.paymentDocument(20095192L, "IFT0000020095192");

        assertThat(source).isEqualTo(new SourceRef(
                SourceType.PAYMENT_DOCUMENT, "GET /api/v1/clients/{id}/documents", "20095192", "IFT0000020095192"));
    }

    @Test
    void documentListSourceNamesTheBankMethodButNoSingleDocument() {
        assertThat(SourceRef.paymentDocumentList()).isEqualTo(new SourceRef(
                SourceType.PAYMENT_DOCUMENT, "GET /api/v1/clients/{id}/documents", null, null));
    }

    @Test
    void bankSourcesNameTheirMethodAndEntity() {
        assertThat(SourceRef.accountBalance("BY02BPSB30121962750139330010")).isEqualTo(new SourceRef(
                SourceType.ACCOUNT_BALANCE, "GET /api/v1/accounts/{accountNumber}/balance",
                "BY02BPSB30121962750139330010", null));
        assertThat(SourceRef.counterparty("CP-007")).isEqualTo(new SourceRef(
                SourceType.COUNTERPARTY_DIRECTORY, "GET /api/v1/clients/{id}/counterparties", "CP-007", null));
        assertThat(SourceRef.clientProfile(2000000020L)).isEqualTo(new SourceRef(
                SourceType.CLIENT_PROFILE, "GET /api/v1/clients/{id}", "2000000020", null));
    }

    @Test
    void sourcesOutsideTheBankNameNoApi() {
        assertThat(SourceRef.userRequest()).isEqualTo(new SourceRef(SourceType.USER_REQUEST, null, null, null));
        assertThat(SourceRef.serviceDefault()).isEqualTo(new SourceRef(SourceType.SERVICE_DEFAULT, null, null, null));
    }

    @Test
    void bankOperationSignatureJoinsMethodAndTemplate() {
        assertThat(BankOperation.DOCUMENT_SIGN.signature())
                .isEqualTo("POST /api/v1/clients/{id}/documents/{documentId}/sign");
        assertThat(BankOperation.DOCUMENT_FILL.httpMethod()).isEqualTo("PATCH");
        assertThat(BankOperation.values()).hasSize(7);
    }

    @Test
    void factWithoutSourceIsRejected() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Fact("Остаток 100.00 BYN", List.of()))
                .withMessageContaining("at least one source");
    }

    @Test
    void factKeepsItsOwnCopyOfSources() {
        List<SourceRef> sources = new ArrayList<>(List.of(SourceRef.userRequest()));
        Fact fact = new Fact("Сумма 500.00 BYN", sources);

        sources.clear();

        assertThat(fact.sources()).containsExactly(SourceRef.userRequest());
    }
}
