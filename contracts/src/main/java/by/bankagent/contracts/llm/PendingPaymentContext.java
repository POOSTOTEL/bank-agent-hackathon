package by.bankagent.contracts.llm;

import java.time.Instant;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** Tells the model that a prepared payment of this chat is waiting for the user's confirmation. */
public record PendingPaymentContext(@NotBlank String intentId, @NotNull Instant expiresAt) {
}
