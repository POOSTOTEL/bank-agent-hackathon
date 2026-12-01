package by.bankagent.contracts.agent;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

/**
 * @param profiles model profiles to run the reference scenarios on
 */
public record EvalRunRequest(@NotEmpty List<@NotBlank String> profiles) {

    public EvalRunRequest {
        profiles = profiles == null ? List.of() : List.copyOf(profiles);
    }
}
