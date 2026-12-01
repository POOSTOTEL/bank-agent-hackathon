package by.bankagent.bankadapter.bank;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

/** The only bank method that answers in snake_case. */
public record BankCounterparty(
        @JsonProperty("counterparty_id") String counterpartyId,
        String name,
        String unp,
        String account,
        @Nullable String bank,
        @Nullable String bic) {
}
