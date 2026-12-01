package by.bankagent.mock.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class DocumentStatusTest {

    @Test
    void findsStatusByBankCode() {
        assertThat(DocumentStatus.ofId(17041)).isEqualTo(DocumentStatus.EXECUTED);
        assertThat(DocumentStatus.ofId(17010)).isEqualTo(DocumentStatus.READY_TO_SIGN);
    }

    @Test
    void refusesUnknownBankCode() {
        assertThatThrownBy(() -> DocumentStatus.ofId(17015))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Unknown document status id 17015");
    }
}
