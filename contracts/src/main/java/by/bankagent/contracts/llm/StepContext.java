package by.bankagent.contracts.llm;

import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;

/**
 * Facts the model needs besides the conversation.
 *
 * @param currentDate    today in the bank's time zone; relative periods are resolved against it
 * @param language       ISO 639-1 code of the language to answer in
 * @param clientName     name of the client the dialog is held with
 * @param glossaryHints  expansions of the jargon found in the last user message; null is read as empty
 * @param pendingPayment set while a prepared payment awaits confirmation in this chat
 */
public record StepContext(
        @NotNull LocalDate currentDate,
        @NotBlank String language,
        @NotBlank String clientName,
        List<@Valid GlossaryHint> glossaryHints,
        @Nullable @Valid PendingPaymentContext pendingPayment) {

    public StepContext {
        glossaryHints = glossaryHints == null ? List.of() : List.copyOf(glossaryHints);
    }
}
