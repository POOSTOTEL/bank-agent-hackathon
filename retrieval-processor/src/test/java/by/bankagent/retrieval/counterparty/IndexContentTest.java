package by.bankagent.retrieval.counterparty;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class IndexContentTest {

    private static final CounterpartyEntry ASTRA_FIRST =
            new CounterpartyEntry("CP-007", null, "ООО АСТРА", "200000107", "BY01", "Банк", "BIC1");
    private static final CounterpartyEntry ASTRA_SECOND =
            new CounterpartyEntry("CP-016", null, "ООО АСТРА", "200000107", "BY02", "Банк", "BIC1");

    @Test
    void keepsDirectoryEntriesInOrder() {
        assertThat(IndexContent.of(List.of(ASTRA_FIRST, ASTRA_SECOND), List.of()))
                .containsExactly(ASTRA_FIRST, ASTRA_SECOND);
    }

    @Test
    void keepsFirstOfDirectoryEntriesWithTheSameAccount() {
        CounterpartyEntry duplicate =
                new CounterpartyEntry("CP-099", null, "АСТРА", "200000107", "BY01", "Банк", "BIC1");

        assertThat(IndexContent.of(List.of(ASTRA_FIRST, duplicate), List.of())).containsExactly(ASTRA_FIRST);
    }

    @Test
    void addsRecipientKnownOnlyFromPaymentsWithItsLatestDocument() {
        PaidRecipient earlier = new PaidRecipient(20095200L, "ООО Тета", "200000108", "BY08", "Банк", "BIC1");
        PaidRecipient latest = new PaidRecipient(20095300L, "ООО ТЕТА", "200000108", "BY08", "Банк Т", "BIC2");
        PaidRecipient middle = new PaidRecipient(20095250L, "ООО Тета", "200000108", "BY08", "Банк", "BIC1");

        assertThat(IndexContent.of(List.of(ASTRA_FIRST), List.of(earlier, latest, middle))).containsExactly(
                ASTRA_FIRST,
                new CounterpartyEntry(null, 20095300L, "ООО ТЕТА", "200000108", "BY08", "Банк Т", "BIC2"));
    }

    @Test
    void skipsPaymentToAccountFromDirectory() {
        PaidRecipient toDirectoryAccount =
                new PaidRecipient(20095200L, "ООО АСТРА", "200000107", "BY01", "Банк", "BIC1");

        assertThat(IndexContent.of(List.of(ASTRA_FIRST), List.of(toDirectoryAccount))).containsExactly(ASTRA_FIRST);
    }

    @Test
    void addsAccountPaidToButMissingFromDirectoryOfKnownCounterparty() {
        PaidRecipient toAnotherAccount =
                new PaidRecipient(20095200L, "ООО АСТРА", "200000107", "BY03", null, null);

        assertThat(IndexContent.of(List.of(ASTRA_FIRST), List.of(toAnotherAccount))).containsExactly(
                ASTRA_FIRST, new CounterpartyEntry(null, 20095200L, "ООО АСТРА", "200000107", "BY03", null, null));
    }

    @Test
    void isEmptyForClientWithoutDirectoryAndPayments() {
        assertThat(IndexContent.of(List.of(), List.of())).isEmpty();
    }
}
