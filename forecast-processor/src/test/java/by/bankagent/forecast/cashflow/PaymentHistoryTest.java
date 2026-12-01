package by.bankagent.forecast.cashflow;

import static by.bankagent.forecast.cashflow.TestData.ACCOUNT;
import static by.bankagent.forecast.cashflow.TestData.CURRENCY;
import static by.bankagent.forecast.cashflow.TestData.LANDLORD;
import static by.bankagent.forecast.cashflow.TestData.SECOND_ACCOUNT;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import by.bankagent.forecast.cashflow.BankDocument.State;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class PaymentHistoryTest {

    private static final LocalDate DOCUMENT_DATE = LocalDate.parse("2026-11-02");
    private static final LocalDate EXECUTION_DATE = LocalDate.parse("2026-11-03");

    @Test
    void turnsExecutedDocumentIntoPaymentDatedByExecution() {
        BankDocument document = document(1, State.EXECUTED, DOCUMENT_DATE, EXECUTION_DATE, "950.005", CURRENCY, ACCOUNT);

        PaymentHistory history = PaymentHistory.of(List.of(document), CURRENCY, null);

        assertThat(history.executed()).containsExactly(new ExecutedPayment(
                1, "IFT1", EXECUTION_DATE, new BigDecimal("950.01"), ACCOUNT, LANDLORD, "Аренда"));
        assertThat(history.accepted()).isEmpty();
        assertThat(history.firstExecutionDate()).contains(EXECUTION_DATE);
        assertThat(history.lastExecutionDate()).contains(EXECUTION_DATE);
    }

    @Test
    void datesExecutedDocumentByDocumentDateWhenExecutionMomentIsMissing() {
        BankDocument document = document(1, State.EXECUTED, DOCUMENT_DATE, null, "950.00", CURRENCY, ACCOUNT);

        PaymentHistory history = PaymentHistory.of(List.of(document), CURRENCY, null);

        assertThat(history.executed()).extracting(ExecutedPayment::date).containsExactly(DOCUMENT_DATE);
    }

    @Test
    void leavesOutExecutedDocumentWithoutDateOrAmount() {
        BankDocument undated = document(1, State.EXECUTED, null, null, "950.00", CURRENCY, ACCOUNT);
        BankDocument withoutAmount = document(2, State.EXECUTED, DOCUMENT_DATE, EXECUTION_DATE, null, CURRENCY, ACCOUNT);

        PaymentHistory history = PaymentHistory.of(List.of(undated, withoutAmount), CURRENCY, null);

        assertThat(history.executed()).isEmpty();
        assertThat(history.firstExecutionDate()).isEmpty();
        assertThat(history.lastExecutionDate()).isEmpty();
    }

    @Test
    void keepsAcceptedDocumentWithItsDocumentDate() {
        BankDocument document = document(7, State.ACCEPTED, DOCUMENT_DATE, null, "920.40", null, ACCOUNT);

        PaymentHistory history = PaymentHistory.of(List.of(document), CURRENCY, null);

        assertThat(history.accepted()).containsExactly(
                new AcceptedDocument(7, DOCUMENT_DATE, new BigDecimal("920.40"), ACCOUNT, LANDLORD, "Аренда"));
        assertThat(history.executed()).isEmpty();
        assertThat(history.acceptedWithoutAmount()).isEmpty();
    }

    @Test
    void reportsAcceptedDocumentWithoutAmountSeparately() {
        BankDocument document = document(7, State.ACCEPTED, DOCUMENT_DATE, null, null, CURRENCY, ACCOUNT);

        PaymentHistory history = PaymentHistory.of(List.of(document), CURRENCY, null);

        assertThat(history.accepted()).isEmpty();
        assertThat(history.acceptedWithoutAmount()).containsExactly(7L);
    }

    @Test
    void countsDocumentsInOtherCurrencyWithoutUsingThem() {
        BankDocument dollars = document(1, State.EXECUTED, DOCUMENT_DATE, EXECUTION_DATE, "100.00", "USD", ACCOUNT);
        BankDocument acceptedDollars = document(2, State.ACCEPTED, DOCUMENT_DATE, null, "100.00", "USD", ACCOUNT);
        BankDocument roubles = document(3, State.EXECUTED, DOCUMENT_DATE, EXECUTION_DATE, "100.00", CURRENCY, ACCOUNT);

        PaymentHistory history = PaymentHistory.of(List.of(dollars, acceptedDollars, roubles), CURRENCY, null);

        assertThat(history.otherCurrencyCount()).isEqualTo(2);
        assertThat(history.executed()).extracting(ExecutedPayment::documentId).containsExactly(3L);
        assertThat(history.accepted()).isEmpty();
    }

    @Test
    void keepsOnlyDebitsOfRequestedAccount() {
        BankDocument fromRequested = document(1, State.EXECUTED, DOCUMENT_DATE, EXECUTION_DATE, "100.00", CURRENCY, ACCOUNT);
        BankDocument fromOther = document(2, State.EXECUTED, DOCUMENT_DATE, EXECUTION_DATE, "100.00", CURRENCY, SECOND_ACCOUNT);
        BankDocument acceptedFromOther = document(3, State.ACCEPTED, DOCUMENT_DATE, null, null, "USD", SECOND_ACCOUNT);
        BankDocument withoutAccount = document(4, State.ACCEPTED, DOCUMENT_DATE, null, "100.00", CURRENCY, null);

        PaymentHistory history = PaymentHistory.of(
                List.of(fromRequested, fromOther, acceptedFromOther, withoutAccount), CURRENCY, ACCOUNT);

        assertThat(history.executed()).extracting(ExecutedPayment::documentId).containsExactly(1L);
        assertThat(history.accepted()).isEmpty();
        assertThat(history.acceptedWithoutAmount()).isEmpty();
        assertThat(history.otherCurrencyCount()).isZero();
    }

    @Test
    void findsFirstAndLastExecutionDates() {
        BankDocument later = document(1, State.EXECUTED, null, LocalDate.parse("2026-11-20"), "1.00", CURRENCY, ACCOUNT);
        BankDocument earlier = document(2, State.EXECUTED, null, LocalDate.parse("2026-09-05"), "1.00", CURRENCY, ACCOUNT);
        BankDocument middle = document(3, State.EXECUTED, null, LocalDate.parse("2026-10-11"), "1.00", CURRENCY, ACCOUNT);

        PaymentHistory history = PaymentHistory.of(List.of(later, earlier, middle), CURRENCY, null);

        assertThat(history.firstExecutionDate()).contains(LocalDate.parse("2026-09-05"));
        assertThat(history.lastExecutionDate()).contains(LocalDate.parse("2026-11-20"));
    }

    private static BankDocument document(
            long id,
            State state,
            @Nullable LocalDate documentDate,
            @Nullable LocalDate executionDate,
            @Nullable String amount,
            @Nullable String currency,
            @Nullable String payerAccount) {
        return new BankDocument(
                id,
                state,
                "IFT" + id,
                documentDate,
                executionDate,
                amount == null ? null : new BigDecimal(amount),
                currency,
                payerAccount,
                LANDLORD,
                "Аренда");
    }
}
