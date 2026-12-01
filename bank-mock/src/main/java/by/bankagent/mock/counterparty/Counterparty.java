package by.bankagent.mock.counterparty;

import com.fasterxml.jackson.annotation.JsonProperty;

public record Counterparty(
        @JsonProperty("counterparty_id") String id,
        String name,
        String unp,
        String account,
        String bank,
        String bic) {
}
