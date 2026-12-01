package by.bankagent.mock.document;

import jakarta.validation.constraints.NotNull;

record CreateDraftRequest(
        @NotNull(message = "обязательно") DocumentType docType,
        @NotNull(message = "обязательно") ServiceChannel serviceType,
        @NotNull(message = "обязательно") Long customerCreatorId) {
}
