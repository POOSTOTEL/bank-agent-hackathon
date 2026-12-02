package by.bankagent.agent.turn;

import by.bankagent.contracts.common.SourceRef;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * Picks the sources of a step that a fact is about. A step may read many objects of the bank; a fact
 * that names an account, a document or a counterparty gets only their sources, a fact that names none
 * of them (a total, a forecast) keeps all sources of the step.
 */
final class FactSources {

    /** Accounts are often shown masked to their first and last characters, as in {@code BY23...0010}. */
    private static final int MASK_VISIBLE_CHARS = 4;
    private static final int MIN_MASKABLE_LENGTH = 2 * MASK_VISIBLE_CHARS + 1;
    private static final String MASK = "[\\s.…*]+";
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private FactSources() {
    }

    static List<SourceRef> of(String factText, List<SourceRef> stepSources) {
        List<SourceRef> named = stepSources.stream()
                .filter(source -> isNamedIn(factText, source))
                .toList();
        return named.isEmpty() ? stepSources : named;
    }

    private static boolean isNamedIn(String factText, SourceRef source) {
        String text = factText.toUpperCase(Locale.ROOT);
        String compact = WHITESPACE.matcher(text).replaceAll("");
        return Stream.of(source.entityId(), source.reference())
                .anyMatch(identifier -> isNamed(text, compact, identifier));
    }

    private static boolean isNamed(String text, String compactText, @Nullable String identifier) {
        if (identifier == null || identifier.isBlank()) {
            return false;
        }
        String id = identifier.toUpperCase(Locale.ROOT);
        return compactText.contains(id) || isNamedMasked(text, id);
    }

    private static boolean isNamedMasked(String text, String id) {
        if (id.length() < MIN_MASKABLE_LENGTH) {
            return false;
        }
        Pattern masked = Pattern.compile(Pattern.quote(id.substring(0, MASK_VISIBLE_CHARS)) + MASK
                + Pattern.quote(id.substring(id.length() - MASK_VISIBLE_CHARS)));
        return masked.matcher(text).find();
    }
}
