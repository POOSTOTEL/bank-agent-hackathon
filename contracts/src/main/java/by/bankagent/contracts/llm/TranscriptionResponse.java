package by.bankagent.contracts.llm;

import org.jspecify.annotations.Nullable;

/**
 * @param text     recognized speech
 * @param language ISO 639-1 code detected by the model
 */
public record TranscriptionResponse(String text, @Nullable String language, String model) {
}
