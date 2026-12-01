package by.bankagent.bankadapter.bank;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.jspecify.annotations.Nullable;

/** A bank document with its requisites in the EAV form. */
public record BankDocument(
        long id,
        @Nullable List<BankAttribute> attributes,
        Status status,
        long customerCreatorId,
        @JsonProperty("isFavorite") boolean favorite) {

    /**
     * @param name                status as the bank words it, for example {@code Черновик}
     * @param businessDescription rejection reason or the list of unfilled requisites of a draft
     */
    public record Status(int id, @Nullable String name, @Nullable String businessDescription) {
    }
}
