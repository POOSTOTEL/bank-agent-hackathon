package by.bankagent.mock.document;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;

record FillRequest(
        @JsonProperty("isFavorite") @Nullable Boolean favorite,
        @NotNull(message = "обязательно") List<@Valid Requisite> attributes) {

    record Requisite(@NotBlank(message = "обязательно") String enumName, @Nullable String value) {
    }
}
