package by.bankagent.agent.turn;

import static org.assertj.core.api.Assertions.assertThat;

import by.bankagent.contracts.common.SourceRef;
import java.util.List;
import org.junit.jupiter.api.Test;

class FactSourcesTest {

    private static final SourceRef FIRST_ACCOUNT = SourceRef.accountBalance("BY23AKBB30120000000000000010");
    private static final SourceRef SECOND_ACCOUNT = SourceRef.accountBalance("BY54AKBB30120000000000000020");
    private static final SourceRef DOCUMENT = SourceRef.paymentDocument(20095347L, "IFT0000020095347");
    private static final SourceRef COUNTERPARTY = SourceRef.counterparty("CP-002");
    private static final List<SourceRef> STEP_SOURCES =
            List.of(FIRST_ACCOUNT, SECOND_ACCOUNT, DOCUMENT, COUNTERPARTY, SourceRef.userRequest());

    @Test
    void factAboutOneAccountGetsOnlyThatAccount() {
        assertThat(FactSources.of("Остаток на счёте BY23AKBB30120000000000000010: 24950.00 BYN", STEP_SOURCES))
                .containsExactly(FIRST_ACCOUNT);
    }

    @Test
    void accountIsRecognizedWhenMaskedOrWrittenInGroups() {
        assertThat(FactSources.of("Остаток на счёте BY23...0010 - 24 950,00 BYN", STEP_SOURCES))
                .containsExactly(FIRST_ACCOUNT);
        assertThat(FactSources.of("На by54…0020 лежит 18 567,50", STEP_SOURCES)).containsExactly(SECOND_ACCOUNT);
        assertThat(FactSources.of("Счёт BY54 AKBB 3012 0000 0000 0000 0020", STEP_SOURCES))
                .containsExactly(SECOND_ACCOUNT);
    }

    @Test
    void maskThatHidesNothingDoesNotMatchAnotherAccount() {
        assertThat(FactSources.of("Счёт BY230010", STEP_SOURCES)).isEqualTo(STEP_SOURCES);
    }

    @Test
    void documentIsRecognizedByIdOrBankReference() {
        assertThat(FactSources.of("Документ 20095347 исполнен", STEP_SOURCES)).containsExactly(DOCUMENT);
        assertThat(FactSources.of("Референс ift0000020095347", STEP_SOURCES)).containsExactly(DOCUMENT);
    }

    @Test
    void factNamingSeveralObjectsGetsEachOfThem() {
        assertThat(FactSources.of("BY23...0010 и BY54...0020, контрагент CP-002", STEP_SOURCES))
                .containsExactly(FIRST_ACCOUNT, SECOND_ACCOUNT, COUNTERPARTY);
    }

    @Test
    void factNamingNoObjectKeepsAllSourcesOfTheStep() {
        assertThat(FactSources.of("Прогнозный остаток на 31.12.2026 - 39 420,78 BYN", STEP_SOURCES))
                .isEqualTo(STEP_SOURCES);
    }

    @Test
    void stepWithoutSourcesGivesNoSources() {
        assertThat(FactSources.of("Банк отклонил сумму", List.of())).isEmpty();
    }
}
