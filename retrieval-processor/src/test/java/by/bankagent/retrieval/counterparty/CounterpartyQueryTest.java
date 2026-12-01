package by.bankagent.retrieval.counterparty;

import static org.assertj.core.api.Assertions.assertThat;

import by.bankagent.retrieval.counterparty.CounterpartyQuery.ByAccount;
import by.bankagent.retrieval.counterparty.CounterpartyQuery.ByName;
import by.bankagent.retrieval.counterparty.CounterpartyQuery.ByUnp;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CounterpartyQueryTest {

    @ParameterizedTest
    @ValueSource(strings = {"200000107", " 200000107 ", "200 000 107"})
    void readsNineDigitsAsUnp(String query) {
        assertThat(CounterpartyQuery.parse(query)).isEqualTo(new ByUnp("200000107"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "BY96BPSB30121962750139390000", "by96bpsb30121962750139390000", "BY96 BPSB 3012 1962 7501 3939 0000"})
    void readsBelarusianIbanAsAccount(String query) {
        assertThat(CounterpartyQuery.parse(query)).isEqualTo(new ByAccount("BY96BPSB30121962750139390000"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"20000010", "2000001070", "BY96BPSB3012196275013939000", "BY96BPSB301219627501393900001"})
    void doesNotTakeNumberOfAnotherLengthForUnpOrAccount(String query) {
        assertThat(CounterpartyQuery.parse(query)).isInstanceOf(ByName.class);
    }

    @Test
    void readsEverythingElseAsNormalizedName() {
        assertThat(CounterpartyQuery.parse("ООО «АСТРА»")).isEqualTo(new ByName("астра"));
    }
}
