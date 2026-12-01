package by.bankagent.mock.document;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;

record SignRequest(
        @NotNull(message = "обязательно") Long signerId,
        @Nullable Long postClientSignerId,
        @NotBlank(message = "обязательно") String signType,
        @NotBlank(message = "обязательно") String signature,
        @Nullable String certificateSerial) {
}
