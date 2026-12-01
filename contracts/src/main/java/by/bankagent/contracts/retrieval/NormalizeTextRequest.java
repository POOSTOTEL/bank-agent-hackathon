package by.bankagent.contracts.retrieval;

import jakarta.validation.constraints.NotBlank;

public record NormalizeTextRequest(@NotBlank String text) {
}
