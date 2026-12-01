package by.bankagent.retrieval.glossary;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import by.bankagent.contracts.retrieval.GlossaryCategory;
import by.bankagent.contracts.retrieval.GlossaryMatch;
import by.bankagent.contracts.retrieval.GlossaryTerm;
import by.bankagent.contracts.retrieval.NormalizeTextResponse;
import by.bankagent.retrieval.text.WordForms;

/**
 * Finds glossary terms in a text. A term matches whole words only, regardless of case and of "ё/е";
 * jargon and period wordings also match in other case forms, abbreviations and commands only as written.
 * Of the terms that start at the same word the longest one wins.
 */
final class TextNormalizer {

    /** A word may carry a slash or a hyphen inside: "р/с", "бизнес-центр". */
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]+(?:[/-][\\p{L}\\p{N}]+)*");

    private final Map<String, List<CompiledTerm>> termsByFirstWord = new HashMap<>();

    TextNormalizer(List<GlossaryTerm> glossary) {
        for (GlossaryTerm term : glossary) {
            CompiledTerm compiled = CompiledTerm.of(term);
            if (compiled.words().isEmpty()) {
                continue;
            }
            TermWord first = compiled.words().getFirst();
            register(first.folded(), compiled);
            if (!compiled.asWritten() && !first.stem().equals(first.folded())) {
                register(first.stem(), compiled);
            }
        }
    }

    NormalizeTextResponse normalize(String text) {
        List<TextWord> words = split(text);
        List<GlossaryMatch> matches = new ArrayList<>();
        StringBuilder normalized = new StringBuilder();
        int copiedUpTo = 0;
        int position = 0;
        while (position < words.size()) {
            Optional<CompiledTerm> found = termAt(words, position);
            if (found.isEmpty()) {
                position++;
                continue;
            }
            CompiledTerm term = found.get();
            int start = words.get(position).start();
            int end = words.get(position + term.words().size() - 1).end();
            String matchedText = text.substring(start, end);
            matches.add(new GlossaryMatch(
                    matchedText, term.source().term(), term.source().canonical(), term.source().category()));
            normalized.append(text, copiedUpTo, start).append(inCaseOf(matchedText, term.source().canonical()));
            copiedUpTo = end;
            position += term.words().size();
        }
        normalized.append(text, copiedUpTo, text.length());
        return new NormalizeTextResponse(text, normalized.toString(), matches);
    }

    private void register(String firstWord, CompiledTerm term) {
        termsByFirstWord.computeIfAbsent(firstWord, key -> new ArrayList<>()).add(term);
    }

    private Optional<CompiledTerm> termAt(List<TextWord> words, int position) {
        TextWord first = words.get(position);
        List<CompiledTerm> candidates = new ArrayList<>(termsByFirstWord.getOrDefault(first.folded(), List.of()));
        if (!first.stem().equals(first.folded())) {
            candidates.addAll(termsByFirstWord.getOrDefault(first.stem(), List.of()));
        }
        return candidates.stream()
                .filter(term -> term.matchesAt(words, position))
                .max(Comparator.comparingInt(term -> term.words().size()));
    }

    /** A sentence that started with a capital letter still does: "Закинь" becomes "Переведи". */
    private static String inCaseOf(String matchedText, String canonical) {
        boolean capitalized = Character.isUpperCase(matchedText.charAt(0))
                && !matchedText.equals(matchedText.toUpperCase(Locale.ROOT));
        if (!capitalized) {
            return canonical;
        }
        return Character.toUpperCase(canonical.charAt(0)) + canonical.substring(1);
    }

    private static List<TextWord> split(String text) {
        List<TextWord> words = new ArrayList<>();
        Matcher matcher = WORD.matcher(text);
        while (matcher.find()) {
            String folded = WordForms.fold(matcher.group());
            words.add(new TextWord(matcher.start(), matcher.end(), folded, WordForms.stem(folded)));
        }
        return words;
    }

    private record TextWord(int start, int end, String folded, String stem) {
    }

    private record TermWord(String folded, String stem) {
    }

    /**
     * @param asWritten the term has no word forms: an abbreviation or a command
     */
    private record CompiledTerm(GlossaryTerm source, List<TermWord> words, boolean asWritten) {

        static CompiledTerm of(GlossaryTerm term) {
            List<TermWord> words = split(term.term()).stream()
                    .map(word -> new TermWord(word.folded(), word.stem()))
                    .toList();
            return new CompiledTerm(term, words, hasNoWordForms(term.category()));
        }

        boolean matchesAt(List<TextWord> text, int position) {
            if (position + words.size() > text.size()) {
                return false;
            }
            for (int offset = 0; offset < words.size(); offset++) {
                if (!sameWord(text.get(position + offset), words.get(offset))) {
                    return false;
                }
            }
            return true;
        }

        private boolean sameWord(TextWord written, TermWord expected) {
            if (written.folded().equals(expected.folded())) {
                return true;
            }
            if (asWritten) {
                return false;
            }
            // The second comparison covers a term that itself ends like a case ending: "соцстраха" - "соцстрах".
            return written.stem().equals(expected.stem()) || written.stem().equals(expected.folded());
        }

        private static boolean hasNoWordForms(GlossaryCategory category) {
            return switch (category) {
                case ABBREVIATION, COMMAND -> true;
                case JARGON, PERIOD -> false;
            };
        }
    }
}
