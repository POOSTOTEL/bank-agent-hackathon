package by.bankagent.contracts.llm;

import org.jspecify.annotations.Nullable;

/**
 * A fact as stated by the model.
 *
 * @param stepId the step the fact is taken from: the id of a tool call of this turn or a {@code stepId}
 *               from the reasoning trace of an earlier turn. The agent moves a fact whose step does not
 *               exist to the assumptions.
 */
public record LlmFact(String text, @Nullable String stepId) {
}
