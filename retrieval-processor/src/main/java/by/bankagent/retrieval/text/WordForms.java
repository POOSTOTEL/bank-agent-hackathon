package by.bankagent.retrieval.text;

import java.util.List;
import java.util.Locale;

/** Brings a word of the user's text and a word of a stored name or term to a comparable form. */
public final class WordForms {

    private static final int MIN_STEM_LENGTH = 3;

    /** Case endings of Russian nouns, longest first. Soft sign and "й" belong to the stem: "кинь" is not "кино". */
    private static final List<String> CASE_ENDINGS = List.of(
            "иями", "ями", "ами", "ием", "иям", "иях", "ией",
            "ию", "ия", "ии", "ие", "ой", "ей", "ом", "ем", "ам", "ям", "ах", "ях", "ов", "ев", "ою", "ею",
            "а", "я", "у", "ю", "ы", "и", "е", "о");

    private WordForms() {
    }

    /** Lower case with "ё" written as "е". */
    public static String fold(String text) {
        return text.toLowerCase(Locale.ROOT).replace('ё', 'е');
    }

    /**
     * Strips one case ending from a folded word, so that "платежку" and "платежка" give the same stem.
     * A word too short to keep a stem of {@value #MIN_STEM_LENGTH} letters is returned unchanged.
     */
    public static String stem(String foldedWord) {
        for (String ending : CASE_ENDINGS) {
            if (foldedWord.endsWith(ending) && foldedWord.length() - ending.length() >= MIN_STEM_LENGTH) {
                return foldedWord.substring(0, foldedWord.length() - ending.length());
            }
        }
        return foldedWord;
    }
}
