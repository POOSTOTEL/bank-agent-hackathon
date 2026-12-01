package by.bankagent.contracts.agent.tool;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Why a tool call failed, in a form the model can explain to the user.
 *
 * @param code      error code of the failed dependency ({@code BANK_UNAVAILABLE}, {@code PAYMENT_AMOUNT_INVALID})
 *                  or of the argument check
 * @param message   localized text
 * @param retryable repeating the call later may succeed
 * @param details   extension members of the dependency's ProblemDetail, for example {@code clarifications};
 *                  null is read as empty
 */
public record ToolError(String code, String message, boolean retryable, Map<String, Object> details) {

    public ToolError {
        details = details == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(details));
    }
}
